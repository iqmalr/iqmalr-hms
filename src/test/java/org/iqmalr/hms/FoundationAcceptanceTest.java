package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

class FoundationAcceptanceTest extends ConcurrencyTestSupport {
    Map<String, Object> schedule(String practitionerId, String departmentId, String day, String start, String end) {
        return Map.of("practitionerId", practitionerId, "departmentId", departmentId, "dayOfWeek", day,
                "startTime", start, "endTime", end, "quota", 5);
    }

    String tomorrow() {
        return LocalDate.now(ZONE).plusDays(1).getDayOfWeek().name();
    }

    String practitioner(Clinic clinic) throws Exception {
        return post(201, "/api/v1/practitioners", clinic.admin(),
                Map.of("name", "dr. Extra " + SEQUENCE.incrementAndGet(), "type", "DOCTOR")).path("id").asString();
    }

    @Test
    void adminOnlyEndpointsRejectEveryOtherRole() throws Exception {
        Clinic clinic = newClinic(5);
        UUID anyId = UUID.randomUUID();
        Map<String, Map<String, Object>> posts = Map.of(
                "/api/v1/departments", Map.of("name", "Nope"),
                "/api/v1/practitioners", Map.of("name", "Nope", "type", "DOCTOR"),
                "/api/v1/services", Map.of("name", "Nope", "category", "PROCEDURE", "price", 1),
                "/api/v1/facilities", Map.of("name", "Nope"),
                "/api/v1/users", Map.of("username", "nope" + anyId, "password", PASSWORD, "roles", List.of("NURSE")),
                "/api/v1/practice-schedules", schedule(anyId.toString(), anyId.toString(), "MONDAY", "08:00:00", "09:00:00"));
        List<String> others = List.of(clinic.registration(), clinic.nurse(), clinic.doctor(), clinic.pharmacist(), clinic.cashier());

        for (String token : others) {
            posts.forEach((path, body) -> {
                try {
                    post(403, path, token, body);
                } catch (Exception e) {
                    throw new AssertionError(path, e);
                }
            });
            get(403, "/api/v1/users", token);
            get(403, "/api/v1/facilities", token);
            get(403, "/api/v1/audit-logs", token);
            get(403, "/api/v1/outbox-events", token);
            put(403, "/api/v1/users/" + anyId + "/roles", token, Map.of("roles", List.of("ADMIN")));
        }
        assertEquals(200, statusOf(HttpMethod.GET, "/api/v1/users", clinic.admin(), null));
    }

    @Test
    void aUserCanHoldSeveralRolesAndRoleChangesApplyFromTheNextLogin() throws Exception {
        Clinic clinic = newClinic(5);
        String userId = createUser(clinic.admin(), "multi" + clinic.facilityId(), "NURSE", clinic.facilityId());
        put(200, "/api/v1/users/" + userId + "/roles", clinic.admin(), Map.of("roles", List.of("NURSE", "REGISTRATION")));
        String token = login("multi" + clinic.facilityId());

        String patientId = post(201, "/api/v1/patients", token, patientBody()).path("id").asString();
        String encounterId = post(201, "/api/v1/encounters", token, visitBody(clinic, patientId)).path("id").asString();
        post(200, "/api/v1/encounters/" + encounterId + "/check-in", token, null);
        post(403, "/api/v1/encounters/" + encounterId + "/call", token, null);

        put(200, "/api/v1/users/" + userId + "/roles", clinic.admin(), Map.of("roles", List.of("PHARMACIST")));
        String pharmacistOnly = login("multi" + clinic.facilityId());
        post(403, "/api/v1/patients", pharmacistOnly, patientBody());
        get(200, "/api/v1/stock/batches", pharmacistOnly);
    }

    @Test
    void anotherFacilityCannotReadOrChangeDepartmentsSchedulesOrServices() throws Exception {
        Clinic clinicA = newClinic(5);
        Clinic clinicB = newClinic(5);
        String serviceA = service(clinicA);
        String scheduleA = clinicA.scheduleId();
        Map<String, Object> scheduleBody = schedule(UUID.randomUUID().toString(), clinicA.departmentId(), "MONDAY", "08:00:00", "09:00:00");

        assertEquals(1, get(200, "/api/v1/departments", clinicB.admin()).size());
        assertEquals(0, get(200, "/api/v1/practice-schedules?departmentId=" + clinicA.departmentId(), clinicB.admin()).size());
        for (JsonNode listed : get(200, "/api/v1/services", clinicB.admin())) {
            assertNotEquals(serviceA, listed.path("id").asString());
        }
        put(404, "/api/v1/departments/" + clinicA.departmentId(), clinicB.admin(), Map.of("name", "Hijacked"));
        call(404, HttpMethod.DELETE, "/api/v1/departments/" + clinicA.departmentId(), clinicB.admin(), null);
        put(404, "/api/v1/practice-schedules/" + scheduleA, clinicB.admin(), scheduleBody);
        call(404, HttpMethod.DELETE, "/api/v1/practice-schedules/" + scheduleA, clinicB.admin(), null);
        put(404, "/api/v1/services/" + serviceA, clinicB.admin(), Map.of("name", "Hijacked", "category", "PROCEDURE", "price", 1));
        call(404, HttpMethod.DELETE, "/api/v1/services/" + serviceA, clinicB.admin(), null);

        assertEquals(clinicA.departmentId(), get(200, "/api/v1/departments", clinicA.admin()).path(0).path("id").asString());
    }

    @Test
    void switchingFacilityChangesWhichDataIsVisibleAndUnassignedFacilitiesAreRefused() throws Exception {
        Clinic clinicA = newClinic(5);
        Clinic clinicB = newClinic(5);
        Clinic clinicC = newClinic(5);
        String username = "float" + clinicA.facilityId();
        String userId = createUser(clinicA.admin(), username, "NURSE", clinicA.facilityId());
        put(200, "/api/v1/users/" + userId + "/facilities", clinicA.admin(),
                Map.of("facilityIds", List.of(clinicA.facilityId(), clinicB.facilityId())));

        JsonNode choice = post(200, "/api/v1/auth/login", null, Map.of("username", username, "password", PASSWORD));
        assertTrue(choice.path("accessToken").isNull());
        assertEquals(2, choice.path("facilities").size());
        String inA = post(200, "/api/v1/auth/login", null, Map.of("username", username, "password", PASSWORD, "facilityId", clinicA.facilityId()))
                .path("accessToken").asString();
        assertEquals(clinicA.departmentId(), get(200, "/api/v1/departments", inA).path(0).path("id").asString());

        String inB = post(200, "/api/v1/auth/switch-facility", inA, Map.of("facilityId", clinicB.facilityId())).path("accessToken").asString();

        assertEquals(1, get(200, "/api/v1/departments", inB).size());
        assertEquals(clinicB.departmentId(), get(200, "/api/v1/departments", inB).path(0).path("id").asString());
        assertEquals(clinicA.departmentId(), get(200, "/api/v1/departments", inA).path(0).path("id").asString());
        post(403, "/api/v1/auth/switch-facility", inB, Map.of("facilityId", clinicC.facilityId()));
        post(403, "/api/v1/auth/login", null, Map.of("username", username, "password", PASSWORD, "facilityId", clinicC.facilityId()));
    }

    @Test
    void creatingUpdatingAndDeletingADepartmentEachWriteOneAuditEntry() throws Exception {
        Clinic clinic = newClinic(5);
        String id = post(201, "/api/v1/departments", clinic.admin(), Map.of("name", "Dental " + SEQUENCE.incrementAndGet())).path("id").asString();
        assertEquals(1, auditCount("CREATE", id, clinic));
        assertEquals(0, auditCount("UPDATE", id, clinic));

        put(200, "/api/v1/departments/" + id, clinic.admin(), Map.of("name", "Dental renamed " + SEQUENCE.incrementAndGet()));
        assertEquals(1, auditCount("UPDATE", id, clinic));

        call(200, HttpMethod.DELETE, "/api/v1/departments/" + id, clinic.admin(), null);
        assertEquals(1, auditCount("DELETE", id, clinic));
        assertEquals(1, auditCount("CREATE", id, clinic));

        Clinic other = newClinic(5);
        for (JsonNode entry : get(200, "/api/v1/audit-logs?entityType=Department&size=200", other.admin()).path("content")) {
            assertNotEquals(id, entry.path("entityId").asString());
        }
    }

    @Test
    void auditEntriesCannotBeChangedThroughTheApiOrTheDatabase() throws Exception {
        Clinic clinic = newClinic(5);
        String id = post(201, "/api/v1/departments", clinic.admin(), Map.of("name", "Audit " + SEQUENCE.incrementAndGet())).path("id").asString();
        String auditId = jdbc.queryForObject("SELECT id::text FROM t_audit_log WHERE entity_id = ? AND action = 'CREATE'", String.class, id);

        for (HttpMethod method : List.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE)) {
            for (String path : List.of("/api/v1/audit-logs", "/api/v1/audit-logs/" + auditId)) {
                int status = statusOf(method, path, clinic.admin(), Map.of("action", "X"));
                assertTrue(status == 404 || status == 405, method + " " + path + " -> " + status);
            }
        }
        assertThrows(Exception.class, () -> jdbc.update("UPDATE t_audit_log SET action = 'READ' WHERE id = ?::uuid", auditId));
        assertThrows(Exception.class, () -> jdbc.update("DELETE FROM t_audit_log WHERE id = ?::uuid", auditId));
    }

    @Test
    void overlappingSchedulesForOnePractitionerAreRejected() throws Exception {
        Clinic clinic = newClinic(5);
        String practitioner = practitioner(clinic);
        String day = tomorrow();
        String base = "/api/v1/practice-schedules";
        String morning = post(201, base, clinic.admin(), schedule(practitioner, clinic.departmentId(), day, "10:00:00", "12:00:00")).path("id").asString();

        post(409, base, clinic.admin(), schedule(practitioner, clinic.departmentId(), day, "11:00:00", "13:00:00"));
        post(409, base, clinic.admin(), schedule(practitioner, clinic.departmentId(), day, "09:00:00", "13:00:00"));
        post(409, base, clinic.admin(), schedule(practitioner, clinic.departmentId(), day, "10:30:00", "11:00:00"));
        post(400, base, clinic.admin(), schedule(practitioner, clinic.departmentId(), day, "12:00:00", "12:00:00"));
        String afternoon = post(201, base, clinic.admin(), schedule(practitioner, clinic.departmentId(), day, "12:00:00", "14:00:00")).path("id").asString();
        post(201, base, clinic.admin(), schedule(practitioner, clinic.departmentId(), LocalDate.now(ZONE).plusDays(2).getDayOfWeek().name(), "10:00:00", "12:00:00"));
        post(201, base, clinic.admin(), schedule(practitioner(clinic), clinic.departmentId(), day, "10:00:00", "12:00:00"));

        put(409, base + "/" + afternoon, clinic.admin(), schedule(practitioner, clinic.departmentId(), day, "11:00:00", "13:00:00"));
        put(200, base + "/" + morning, clinic.admin(), schedule(practitioner, clinic.departmentId(), day, "10:00:00", "12:00:00"));
        put(200, base + "/" + afternoon, clinic.admin(), schedule(practitioner, clinic.departmentId(), day, "12:30:00", "14:00:00"));
    }

    @Test
    void icd10SearchMatchesCodePrefixOrTextAndIsPaged() throws Exception {
        Clinic clinic = newClinic(5);
        String csv = "code,description\nZQ1.1,Quokka bite\nZQ1.2,Quokka scratch\nZQ1.3,Quokka fever\nZQ1.4,Numbat bite\nZQ1.5,Numbat fever\n";
        MvcResult denied = mvc.perform(multipart("/api/v1/icd10/import")
                .file(new MockMultipartFile("file", "icd10.csv", "text/csv", csv.getBytes()))
                .header("Authorization", "Bearer " + clinic.doctor())).andReturn();
        assertEquals(403, denied.getResponse().getStatus());
        MvcResult imported = mvc.perform(multipart("/api/v1/icd10/import")
                .file(new MockMultipartFile("file", "icd10.csv", "text/csv", csv.getBytes()))
                .header("Authorization", "Bearer " + clinic.admin())).andReturn();
        assertEquals(200, imported.getResponse().getStatus(), imported.getResponse().getContentAsString());

        JsonNode firstPage = get(200, "/api/v1/icd10?q=ZQ1&size=2&page=0", clinic.doctor()).path("content");
        JsonNode secondPage = get(200, "/api/v1/icd10?q=ZQ1&size=2&page=1", clinic.doctor()).path("content");
        JsonNode lastPage = get(200, "/api/v1/icd10?q=ZQ1&size=2&page=2", clinic.doctor()).path("content");

        assertEquals(List.of("ZQ1.1", "ZQ1.2"), List.of(firstPage.path(0).path("code").asString(), firstPage.path(1).path("code").asString()));
        assertEquals(2, secondPage.size());
        assertEquals(1, lastPage.size());
        assertEquals("ZQ1.5", lastPage.path(0).path("code").asString());
        assertEquals(1, get(200, "/api/v1/icd10?q=zq1.3", clinic.doctor()).path("content").size());
        assertEquals(3, get(200, "/api/v1/icd10?q=quokka", clinic.doctor()).path("content").size());
        assertEquals(0, get(200, "/api/v1/icd10?q=nothing-matches-this", clinic.doctor()).path("content").size());
    }

    private String service(Clinic clinic) throws Exception {
        return post(201, "/api/v1/services", clinic.admin(),
                Map.of("name", "Private " + SEQUENCE.incrementAndGet(), "category", "PROCEDURE", "price", 1000)).path("id").asString();
    }

    private long auditCount(String action, String entityId, Clinic clinic) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM t_audit_log
                WHERE action = ? AND entity_type = 'Department' AND entity_id = ? AND facility_id = ?::uuid AND username = 'admin'""",
                Long.class, action, entityId, clinic.facilityId());
    }
}
