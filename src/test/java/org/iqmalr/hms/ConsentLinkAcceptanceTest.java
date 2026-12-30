package org.iqmalr.hms;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsentLinkAcceptanceTest extends ConcurrencyTestSupport {
    @BeforeEach
    void resetStub() {
        SATUSEHAT.reset();
    }

    Clinic clinicWithCredentials() throws Exception {
        Clinic clinic = newClinic(10);
        giveCredentials(clinic, "rme-" + SEQUENCE.incrementAndGet());
        return clinic;
    }

    String path(String encounterId) {
        return "/api/v1/encounters/" + encounterId + "/consent-link";
    }

    long auditEntries(String encounterId) {
        return jdbc.queryForObject("SELECT count(*) FROM t_audit_log WHERE entity_type = 'ConsentLink' AND entity_id = ?",
                Long.class, encounterId);
    }

    @Test
    void theEncountersDoctorGetsALinkAndItIsAudited() throws Exception {
        Clinic clinic = clinicWithCredentials();
        String patientId = patientWithNik(clinic);
        String encounterId = encounterInConsultation(clinic, patientId);

        assertEquals("https://example.test/consent",
                post(201, path(encounterId), clinic.doctor(), null).path("verificationUrl").asString());
        assertEquals("P02478375538",
                jdbc.queryForObject("SELECT ihs_number FROM m_patient WHERE id = ?::uuid", String.class, patientId));
        assertEquals(1, auditEntries(encounterId));
    }

    @Test
    void theNationalEmrOpensOnlyAfterThePatientConsents() throws Exception {
        Clinic clinic = clinicWithCredentials();
        String encounterId = encounterInConsultation(clinic, patientWithNik(clinic));
        String emr = "/api/v1/encounters/" + encounterId + "/national-emr";

        post(409, emr, clinic.doctor(), null);
        assertEquals(0, emrAuditEntries(encounterId));
        SATUSEHAT.grantConsent();
        JsonNode link = post(200, emr, clinic.doctor(), null);

        assertEquals("https://example.test/emr", link.path("shlinkUrl").asString());
        assertEquals(true, link.path("partial").asBoolean());
        assertEquals("incomplete", link.path("warnings").get(0).asString());
        assertEquals(1, emrAuditEntries(encounterId));
        post(403, emr, clinic.nurse(), null);
        post(404, emr, clinicWithCredentials().doctor(), null);
        SATUSEHAT.failResourceCallsWith(500);
        post(502, emr, clinic.doctor(), null);
        SATUSEHAT.recover();

        assertMockFollowsTheSameFlow(SATUSEHAT.calls().stream().filter(call -> call.path().endsWith("/shl")).findFirst().orElseThrow().body());
    }

    void assertMockFollowsTheSameFlow(String body) throws Exception {
        GenericContainer<?> mock = OutboxAcceptanceTest.MOCK;
        if (!mock.isRunning()) {
            mock.start();
        }
        String base = "http://" + mock.getHost() + ":" + mock.getMappedPort(8080);
        assertEquals(200, mockCall("POST", base + "/__admin/scenarios/reset", "").statusCode());
        String rme = base + SatusehatStub.RME_PATH;

        assertEquals("CONSENT_REQUIRED", json.readTree(expect(403, "POST", rme + "/shl", body)).path("data").path("code").asString());
        String verificationUrl = json.readTree(expect(200, "POST", rme + "/chl", body)).path("data").path("verificationUrl").asString();
        expect(200, "GET", base + verificationUrl.substring(verificationUrl.indexOf("/consent")), "");
        assertTrue(json.readTree(expect(200, "POST", rme + "/shl", body)).path("data").path("shlinkUrl").asString().contains("shlink="));
        expect(400, "POST", rme + "/shl", body.replaceFirst("\"practitioner_id\":\"[^\"]*\"", "\"practitioner_id\":\"10000000001\""));
        expect(400, "POST", rme + "/shl", body.replaceFirst("\"practitioner_id\":\"[^\"]*\"", "\"practitioner_id\":\"10000000002\""));
        expect(404, "POST", rme + "/shl", "{}");
    }

    String expect(int status, String method, String url, String body) throws Exception {
        HttpResponse<String> response = mockCall(method, url, body);
        assertEquals(status, response.statusCode(), method + " " + url + " -> " + response.body());
        return response.body();
    }

    HttpResponse<String> mockCall(String method, String url, String body) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(url))
                .header("Authorization", "Bearer mock").header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    long emrAuditEntries(String encounterId) {
        return jdbc.queryForObject("SELECT count(*) FROM t_audit_log WHERE entity_type = 'NationalEmr' AND entity_id = ?",
                Long.class, encounterId);
    }

    @Test
    void otherDoctorsRolesAndFacilitiesAreRefused() throws Exception {
        Clinic clinic = clinicWithCredentials();
        String encounterId = encounterInConsultation(clinic, patientWithNik(clinic));
        String username = "otherdoctor" + SEQUENCE.incrementAndGet();
        createUser(clinic.admin(), username, "DOCTOR", clinic.facilityId());

        post(403, path(encounterId), login(username), null);
        post(403, path(encounterId), clinic.nurse(), null);
        post(404, path(encounterId), clinicWithCredentials().doctor(), null);
        assertEquals(0, SATUSEHAT.calls().size());
    }

    @Test
    void aLinkIsRefusedOutsideTheConsultation() throws Exception {
        Clinic clinic = clinicWithCredentials();

        post(409, path(newEncounter(clinic, patientWithNik(clinic))), clinic.doctor(), null);
        assertEquals(0, SATUSEHAT.calls().size());
    }

    @Test
    void missingSatusehatDataIsAConflict() throws Exception {
        Clinic clinic = clinicWithCredentials();
        String withoutNik = encounterInConsultation(clinic);
        post(409, path(withoutNik), clinic.doctor(), null);

        jdbc.update("UPDATE m_practitioner SET satusehat_practitioner_id = NULL WHERE name LIKE 'dr. Test %' AND id = "
                + "(SELECT practitioner_id FROM t_encounter WHERE id = ?::uuid)", withoutNik);
        post(409, path(withoutNik), clinic.doctor(), null);
        assertEquals(0, SATUSEHAT.calls().size());
    }

    @Test
    void aSatusehatFailureIsABadGatewayAndIsNotAudited() throws Exception {
        Clinic clinic = clinicWithCredentials();
        String encounterId = encounterInConsultation(clinic, patientWithNik(clinic));
        post(201, path(encounterId), clinic.doctor(), null);

        for (int status : new int[]{400, 500}) {
            SATUSEHAT.failResourceCallsWith(status);
            post(502, path(encounterId), clinic.doctor(), null);
        }
        assertEquals(1, auditEntries(encounterId));
    }
}
