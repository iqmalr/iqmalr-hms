package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClinicFlowIntegrationTest {
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7").withExposedPorts(6379);

    static final GenericContainer<?> SATUSEHAT = new GenericContainer<>("wiremock/wiremock:3.9.1")
            .withCopyFileToContainer(MountableFile.forHostPath("wiremock"), "/home/wiremock")
            .withCommand("--global-response-templating")
            .withExposedPorts(8080)
            .waitingFor(Wait.forHttp("/__admin/mappings"));

    static {
        POSTGRES.start();
        REDIS.start();
        SATUSEHAT.start();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
        r.add("spring.data.redis.host", REDIS::getHost);
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        String mock = "http://" + SATUSEHAT.getHost() + ":" + SATUSEHAT.getMappedPort(8080);
        r.add("iqmalrhms.satusehat.auth-url", () -> mock + "/oauth2/v1");
        r.add("iqmalrhms.satusehat.base-url", () -> mock + "/fhir-r4/v1");
        r.add("iqmalrhms.satusehat.poll-interval-ms", () -> "300");
    }

    static final String PASSWORD = "password-12345";
    static final String NIK = "3174010101900001";

    @Autowired MockMvc mvc;
    @Autowired JsonMapper json;
    @Autowired JdbcTemplate jdbc;

    JsonNode call(int expectedStatus, HttpMethod method, String path, String token, Object body) throws Exception {
        MockHttpServletRequestBuilder builder = request(method, path);
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        MvcResult result = mvc.perform(builder).andReturn();
        String content = result.getResponse().getContentAsString();
        assertEquals(expectedStatus, result.getResponse().getStatus(), method + " " + path + " -> " + content);
        return json.readTree(content).path("data");
    }

    JsonNode post(int expectedStatus, String path, String token, Object body) throws Exception {
        return call(expectedStatus, HttpMethod.POST, path, token, body);
    }

    JsonNode put(int expectedStatus, String path, String token, Object body) throws Exception {
        return call(expectedStatus, HttpMethod.PUT, path, token, body);
    }

    JsonNode get(int expectedStatus, String path, String token) throws Exception {
        return call(expectedStatus, HttpMethod.GET, path, token, null);
    }

    String login(String username, String password) throws Exception {
        return post(200, "/api/v1/auth/login", null, Map.of("username", username, "password", password))
                .path("accessToken").asString();
    }

    String createUser(String adminToken, String username, String role, String facilityId) throws Exception {
        return post(201, "/api/v1/users", adminToken, Map.of(
                "username", username, "password", PASSWORD, "roles", List.of(role), "facilityIds", List.of(facilityId)))
                .path("id").asString();
    }

    @Test
    void outpatientVisitFromRegistrationToPayment() throws Exception {
        String admin = login("admin", "admin12345");
        String facilityA = post(201, "/api/v1/facilities", admin, Map.of(
                "name", "Clinic A", "satusehatOrganizationId", "org-a", "satusehatClientId", "client-a", "satusehatClientSecret", "secret-a"))
                .path("id").asString();
        String facilityB = post(201, "/api/v1/facilities", admin, Map.of("name", "Clinic B")).path("id").asString();
        String storedSecret = jdbc.queryForObject("SELECT satusehat_client_secret_encrypted FROM m_facility WHERE id = ?::uuid", String.class, facilityA);
        assertFalse(storedSecret.contains("secret-a"));

        createUser(admin, "reg", "REGISTRATION", facilityA);
        createUser(admin, "nurse", "NURSE", facilityA);
        String doctorUserId = createUser(admin, "doctor", "DOCTOR", facilityA);
        createUser(admin, "pharmacist", "PHARMACIST", facilityA);
        createUser(admin, "cashier", "CASHIER", facilityA);
        String otherDoctorUserId = createUser(admin, "doctor-b", "DOCTOR", facilityB);
        put(200, "/api/v1/users/" + otherDoctorUserId + "/facilities", admin, Map.of("facilityIds", List.of(facilityA, facilityB)));

        String adminA = post(200, "/api/v1/auth/switch-facility", admin, Map.of("facilityId", facilityA)).path("accessToken").asString();
        String reg = login("reg", PASSWORD);
        String nurse = login("nurse", PASSWORD);
        String doctor = login("doctor", PASSWORD);
        String pharmacist = login("pharmacist", PASSWORD);
        String cashier = login("cashier", PASSWORD);

        JsonNode choice = post(200, "/api/v1/auth/login", null, Map.of("username", "doctor-b", "password", PASSWORD));
        assertTrue(choice.path("accessToken").isNull());
        assertEquals(2, choice.path("facilities").size());
        String doctorB = post(200, "/api/v1/auth/login", null, Map.of("username", "doctor-b", "password", PASSWORD, "facilityId", facilityB))
                .path("accessToken").asString();

        String otherDoctorInA = post(200, "/api/v1/auth/switch-facility", doctorB, Map.of("facilityId", facilityA)).path("accessToken").asString();

        post(403, "/api/v1/departments", reg, Map.of("name", "General"));
        String department = post(201, "/api/v1/departments", adminA, Map.of("name", "General", "satusehatLocationId", "loc-1")).path("id").asString();
        String practitioner = post(201, "/api/v1/practitioners", adminA, Map.of(
                "name", "dr. Sari", "type", "DOCTOR", "userId", doctorUserId, "satusehatPractitionerId", "prac-1")).path("id").asString();
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Jakarta"));
        Map<String, Object> scheduleBody = Map.of("practitionerId", practitioner, "departmentId", department,
                "dayOfWeek", today.getDayOfWeek().name(), "startTime", "08:00:00", "endTime", "12:00:00", "quota", 1);
        String schedule = post(201, "/api/v1/practice-schedules", adminA, scheduleBody).path("id").asString();
        post(409, "/api/v1/practice-schedules", adminA, scheduleBody);
        post(201, "/api/v1/services", adminA, Map.of("name", "Registration fee", "category", "REGISTRATION", "price", 10000));
        String procedure = post(201, "/api/v1/services", adminA, Map.of("name", "Wound care", "category", "PROCEDURE", "price", 50000)).path("id").asString();

        MvcResult imported = mvc.perform(multipart("/api/v1/icd10/import")
                .file(new MockMultipartFile("file", "icd10.csv", "text/csv", "code,description\nJ06.9,Acute upper respiratory infection\nK30,Dyspepsia\n".getBytes()))
                .header("Authorization", "Bearer " + adminA)).andReturn();
        assertEquals(200, imported.getResponse().getStatus(), imported.getResponse().getContentAsString());
        assertEquals(1, get(200, "/api/v1/icd10?q=J06", doctor).path("content").size());
        assertEquals(1, get(200, "/api/v1/icd10?q=dyspep", doctor).path("content").size());

        String medicine = post(201, "/api/v1/medicines", pharmacist, Map.of("name", "Amoxicillin 500 mg", "unit", "tablet")).path("id").asString();
        put(200, "/api/v1/medicines/" + medicine + "/price", pharmacist, Map.of("price", 2000));
        String early = post(201, "/api/v1/stock/receive", pharmacist, Map.of(
                "medicineId", medicine, "batchNumber", "B-1", "expiryDate", today.plusDays(30).toString(), "quantity", 5)).path("id").asString();
        String late = post(201, "/api/v1/stock/receive", pharmacist, Map.of(
                "medicineId", medicine, "batchNumber", "B-2", "expiryDate", today.plusDays(90).toString(), "quantity", 10)).path("id").asString();

        Map<String, Object> patientBody = Map.of("nik", NIK, "fullName", "Budi Santoso", "birthDate", "1990-01-01",
                "sex", "MALE", "payerType", "SELF_PAY");
        JsonNode patient = post(201, "/api/v1/patients", reg, patientBody);
        String patientId = patient.path("id").asString();
        assertEquals("00000001", patient.path("mrn").asString());
        assertEquals(NIK, patient.path("nik").asString());
        post(409, "/api/v1/patients", reg, patientBody);
        assertEquals("00000002", post(201, "/api/v1/patients", reg, Map.of(
                "fullName", "Bayi Santoso", "birthDate", today.toString(), "sex", "FEMALE", "payerType", "SELF_PAY")).path("mrn").asString());
        assertEquals("************0001", get(200, "/api/v1/patients/" + patientId, doctor).path("nik").asString());
        assertEquals(1, get(200, "/api/v1/patients?nik=" + NIK, reg).path("content").size());
        assertFalse(jdbc.queryForObject("SELECT nik_encrypted FROM m_patient WHERE id = ?::uuid", String.class, patientId).contains(NIK));
        get(403, "/api/v1/patients/" + patientId, cashier);
        post(201, "/api/v1/patients/" + patientId + "/allergies", nurse, Map.of("substanceText", "amoxicillin", "note", "rash"));

        Map<String, Object> visit = Map.of("patientId", patientId, "scheduleId", schedule, "visitDate", today.toString());
        JsonNode encounter = post(201, "/api/v1/encounters", reg, visit);
        String encounterId = encounter.path("id").asString();
        assertEquals(1, encounter.path("queueNumber").asInt());
        post(409, "/api/v1/encounters", reg, visit);
        String base = "/api/v1/encounters/" + encounterId;

        post(403, base + "/call", reg, null);
        post(409, base + "/call", doctor, null);
        post(200, base + "/check-in", nurse, null);
        post(201, base + "/vital-signs", nurse, Map.of("systolic", 120, "diastolic", 80, "temperature", 36.7));
        Map<String, Object> note = Map.of("subjective", "Cough for 3 days", "assessment", "URI",
                "diagnoses", List.of(Map.of("icd10Code", "J06.9", "primary", true), Map.of("icd10Code", "K30", "primary", false)),
                "procedures", List.of(Map.of("serviceId", procedure, "quantity", 1)));
        put(409, base + "/note", doctor, note);
        post(200, base + "/call", doctor, null);
        put(403, base + "/note", otherDoctorInA, note);
        put(404, base + "/note", doctorB, note);
        put(200, base + "/note", doctor, note);

        Map<String, Object> item = Map.of("medicineId", medicine, "quantity", 8, "instructions", "3x1 after meals");
        put(409, base + "/prescription", doctor, Map.of("items", List.of(item)));
        put(200, base + "/prescription", doctor, Map.of("items", List.of(Map.of(
                "medicineId", medicine, "quantity", 8, "instructions", "3x1 after meals", "allergyOverrideReason", "Tolerated before"))));

        assertEquals("SIGNED", post(200, base + "/note/sign", doctor, null).path("note").path("status").asString());
        assertEquals("PHARMACY", get(200, base, doctor).path("status").asString());
        put(409, base + "/note", doctor, note);
        get(403, base + "/note", cashier);
        String noteId = get(200, base + "/note", doctor).path("note").path("id").asString();
        assertThrows(Exception.class, () -> jdbc.update("UPDATE t_clinical_note SET assessment = 'changed' WHERE id = ?::uuid", noteId));
        post(201, base + "/note/addenda", doctor, Map.of("text", "Patient called back: improving"));
        assertEquals(1, get(200, "/api/v1/patients/" + patientId + "/notes", doctorB).size());

        post(200, base + "/prescription/dispense", pharmacist, null);
        post(409, base + "/prescription/dispense", pharmacist, null);
        assertEquals(0, jdbc.queryForObject("SELECT quantity_on_hand FROM t_stock_batch WHERE id = ?::uuid", Integer.class, early));
        assertEquals(7, jdbc.queryForObject("SELECT quantity_on_hand FROM t_stock_batch WHERE id = ?::uuid", Integer.class, late));
        assertEquals(0, jdbc.queryForObject("""
                SELECT count(*) FROM t_stock_batch b
                WHERE b.quantity_on_hand <> (SELECT coalesce(sum(m.quantity), 0) FROM t_stock_movement m WHERE m.batch_id = b.id)""", Integer.class));

        JsonNode invoice = get(200, base + "/invoice", cashier);
        String invoiceId = invoice.path("invoice").path("id").asString();
        assertEquals(3, invoice.path("items").size());
        assertEquals(76000, invoice.path("invoice").path("totalAmount").asLong());
        JsonNode partial = post(201, "/api/v1/invoices/" + invoiceId + "/payments", cashier, Map.of("amount", 70000, "method", "CASH"));
        assertEquals("PARTIALLY_PAID", partial.path("invoice").path("status").asString());
        String firstPayment = partial.path("payments").path(0).path("id").asString();
        post(409, "/api/v1/invoices/" + invoiceId + "/payments", cashier, Map.of("amount", 7000, "method", "QRIS"));
        assertEquals(6000, post(200, "/api/v1/payments/" + firstPayment + "/void", cashier, Map.of("reason", "Wrong amount"))
                .path("invoice").path("paidAmount").asLong() + 6000);
        post(201, "/api/v1/invoices/" + invoiceId + "/payments", cashier, Map.of("amount", 70000, "method", "CARD", "reference", "EDC-1"));
        assertEquals("PAID", post(201, "/api/v1/invoices/" + invoiceId + "/payments", cashier, Map.of("amount", 6000, "method", "QRIS"))
                .path("invoice").path("status").asString());
        assertEquals("COMPLETED", get(200, base, cashier).path("status").asString());
        post(409, base + "/cancel", reg, Map.of("reason", "Too late"));

        JsonNode summary = get(200, "/api/v1/reports/cashier-daily", cashier);
        assertEquals(76000, summary.path("total").asLong());
        assertEquals(1, summary.path("voided").size());

        assertEquals(1, get(200, "/api/v1/outbox-events", adminA).path("content").size());
        String outboxStatus = null;
        for (int i = 0; i < 100 && !"SENT".equals(outboxStatus); i++) {
            Thread.sleep(200);
            outboxStatus = jdbc.queryForObject("SELECT status FROM t_outbox_event WHERE aggregate_id = ?::uuid", String.class, encounterId);
        }
        assertEquals("SENT", outboxStatus,
                jdbc.queryForObject("SELECT last_error FROM t_outbox_event WHERE aggregate_id = ?::uuid", String.class, encounterId));
        assertTrue(jdbc.queryForObject("SELECT ihs_number FROM m_patient WHERE id = ?::uuid", String.class, patientId).startsWith("P"));
        assertFalse(jdbc.queryForObject("SELECT satusehat_id FROM t_encounter WHERE id = ?::uuid", String.class, encounterId).isBlank());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM t_diagnosis WHERE note_id = ?::uuid AND satusehat_id IS NULL", Integer.class, noteId));
        assertTrue(get(200, "/api/v1/audit-logs?entityType=Department", adminA).path("content").size() >= 1);
        assertTrue(jdbc.queryForObject("SELECT count(*) FROM t_audit_log WHERE action = 'READ' AND patient_id = ?::uuid", Integer.class, patientId) >= 2);
        assertEquals(6, get(200, base + "/history", adminA).size());

        String adminB = post(200, "/api/v1/auth/switch-facility", admin, Map.of("facilityId", facilityB)).path("accessToken").asString();
        assertEquals(0, get(200, "/api/v1/departments", adminB).size());
        get(404, base, doctorB);
        put(404, "/api/v1/departments/" + department, adminB, Map.of("name", "Hijacked"));
        assertEquals(1, get(200, "/api/v1/patients?mrn=00000001", doctorB).path("content").size());
    }
}
