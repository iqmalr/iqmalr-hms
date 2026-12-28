package org.iqmalr.hms;

import org.iqmalr.hms.scheduler.OutboxWorker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.MountableFile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OutboxAcceptanceTest extends ConcurrencyTestSupport {
    @Autowired OutboxWorker worker;
    @Autowired StringRedisTemplate redis;

    static final GenericContainer<?> MOCK = new GenericContainer<>("wiremock/wiremock:3.9.1")
            .withCopyFileToContainer(MountableFile.forHostPath("wiremock"), "/home/wiremock")
            .withCommand("--global-response-templating")
            .withExposedPorts(8080);

    void assertMockAcceptsEverythingSent() throws Exception {
        if (!MOCK.isRunning()) {
            MOCK.start();
        }
        HttpClient http = HttpClient.newHttpClient();
        for (SatusehatStub.Call call : SATUSEHAT.calls()) {
            if (call.method().equals("GET") || !call.path().startsWith(SatusehatStub.BASE_PATH)) {
                continue;
            }
            HttpResponse<String> response = http.send(HttpRequest.newBuilder(
                            URI.create("http://" + MOCK.getHost() + ":" + MOCK.getMappedPort(8080) + call.path()))
                    .header("Authorization", "Bearer mock").header("Content-Type", "application/json")
                    .method(call.method(), HttpRequest.BodyPublishers.ofString(call.body())).build(), HttpResponse.BodyHandlers.ofString());
            assertTrue(response.statusCode() < 300, call.method() + " " + call.path() + " " + call.body() + " -> " + response.body());
        }
    }

    @BeforeEach
    void startFromAnEmptyQueue() {
        jdbc.update("UPDATE t_outbox_event SET status = 'DEAD' WHERE status IN ('PENDING', 'FAILED')");
        SATUSEHAT.reset();
    }

    Clinic clinicWithCredentials(String clientId) throws Exception {
        Clinic clinic = newClinic(10);
        giveCredentials(clinic, clientId);
        return clinic;
    }

    String completedWithNik(Clinic clinic) throws Exception {
        return completedEncounter(clinic, patientWithNik(clinic));
    }

    Map<String, Object> event(String encounterId) {
        return jdbc.queryForMap("""
                SELECT id, status, attempts, last_error, EXTRACT(EPOCH FROM (next_attempt_at - now())) AS seconds_until_retry
                FROM t_outbox_event WHERE aggregate_id = ?::uuid""", encounterId);
    }

    String statusOfEvent(String encounterId) {
        return (String) event(encounterId).get("status");
    }

    int attempts(String encounterId) {
        return ((Number) event(encounterId).get("attempts")).intValue();
    }

    double secondsUntilRetry(String encounterId) {
        return ((Number) event(encounterId).get("seconds_until_retry")).doubleValue();
    }

    void makeDue(String encounterId) {
        jdbc.update("UPDATE t_outbox_event SET next_attempt_at = now() - interval '1 second' WHERE aggregate_id = ?::uuid", encounterId);
    }

    List<String> resourceCalls() {
        List<String> calls = new ArrayList<>();
        for (SatusehatStub.Call call : SATUSEHAT.calls()) {
            if (!call.path().equals(SatusehatStub.TOKEN_PATH)) {
                String[] segments = call.path().substring(SatusehatStub.BASE_PATH.length() + 1).split("/");
                calls.add(call.method() + " " + segments[0]);
            }
        }
        return calls;
    }

    @Test
    void completingAnEncounterWritesOneEventAndNothingEarlier() throws Exception {
        Clinic clinic = clinicWithCredentials("client-events");
        String billed = encounterInBilling(clinic);
        String cancelled = newEncounter(clinic);
        post(200, "/api/v1/encounters/" + cancelled + "/cancel", clinic.registration(), Map.of("reason", "Left"));

        assertEquals(0, eventCount(billed));
        assertEquals(0, eventCount(cancelled));

        String invoice = invoiceOf(clinic, billed).path("invoice").path("id").asString();
        post(201, "/api/v1/invoices/" + invoice + "/payments", clinic.cashier(), Map.of("amount", 10000, "method", "CASH"));

        assertEquals(1, eventCount(billed));
        assertEquals("PENDING", statusOfEvent(billed));
        assertEquals(clinic.facilityId(), jdbc.queryForObject("SELECT facility_id::text FROM t_outbox_event WHERE aggregate_id = ?::uuid", String.class, billed));
        assertEquals(0, eventCount(cancelled));
    }

    @Test
    void aRolledBackCompletionLeavesNoEventAndNoPayment() throws Exception {
        Clinic clinic = clinicWithCredentials("client-rollback");
        String encounterId = encounterInBilling(clinic);
        String invoice = invoiceOf(clinic, encounterId).path("invoice").path("id").asString();
        jdbc.execute("CREATE FUNCTION reject_outbox_insert() RETURNS trigger AS $$ BEGIN RAISE EXCEPTION 'outbox down'; END $$ LANGUAGE plpgsql");
        jdbc.execute("CREATE TRIGGER t_reject_outbox_insert BEFORE INSERT ON t_outbox_event FOR EACH ROW EXECUTE FUNCTION reject_outbox_insert()");
        int status;
        try {
            status = statusOf(HttpMethod.POST, "/api/v1/invoices/" + invoice + "/payments", clinic.cashier(), Map.of("amount", 10000, "method", "CASH"));
        } finally {
            jdbc.execute("DROP TRIGGER t_reject_outbox_insert ON t_outbox_event");
            jdbc.execute("DROP FUNCTION reject_outbox_insert()");
        }

        assertTrue(status >= 400, "status " + status);
        assertEquals(0, eventCount(encounterId));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM t_payment WHERE invoice_id = ?::uuid", Integer.class, invoice));
        assertEquals("BILLING", stateOf(clinic, encounterId));
    }

    @Test
    void aHealthyServerReceivesPatientLookupThenEncounterThenConditionThenFinish() throws Exception {
        Clinic clinic = clinicWithCredentials("client-happy");
        String patientId = patientWithNik(clinic);
        String encounterId = completedEncounter(clinic, patientId);

        worker.poll();

        assertEquals("SENT", statusOfEvent(encounterId));
        assertEquals(List.of("GET Patient", "POST Encounter", "POST Condition", "PUT Encounter"), resourceCalls());
        assertEquals("P02478375538", jdbc.queryForObject("SELECT ihs_number FROM m_patient WHERE id = ?::uuid", String.class, patientId));
        assertNotNull(jdbc.queryForObject("SELECT satusehat_id FROM t_encounter WHERE id = ?::uuid", String.class, encounterId));
        assertEquals(0, jdbc.queryForObject("""
                SELECT count(*) FROM t_diagnosis d JOIN t_clinical_note n ON n.id = d.note_id
                WHERE n.encounter_id = ?::uuid AND d.satusehat_id IS NULL""", Integer.class, encounterId));
    }

    @Test
    void anOutageDoesNotBlockPaymentAndTheEventRecoversWithDoublingBackoff() throws Exception {
        Clinic clinic = clinicWithCredentials("client-outage");
        SATUSEHAT.failResourceCallsWith(500);
        String encounterId = completedWithNik(clinic);
        assertEquals("COMPLETED", stateOf(clinic, encounterId));

        worker.poll();

        assertEquals("FAILED", statusOfEvent(encounterId));
        assertEquals(1, attempts(encounterId));
        assertTrue(event(encounterId).get("last_error").toString().contains("HTTP 500"));
        assertTrue(secondsUntilRetry(encounterId) > 20 && secondsUntilRetry(encounterId) <= 30, "first backoff " + secondsUntilRetry(encounterId));

        long callsBefore = SATUSEHAT.resourceCalls();
        worker.poll();
        assertEquals(callsBefore, SATUSEHAT.resourceCalls());
        assertEquals(1, attempts(encounterId));

        makeDue(encounterId);
        worker.poll();
        assertEquals(2, attempts(encounterId));
        assertTrue(secondsUntilRetry(encounterId) > 50 && secondsUntilRetry(encounterId) <= 60, "second backoff " + secondsUntilRetry(encounterId));

        SATUSEHAT.recover();
        makeDue(encounterId);
        worker.poll();
        assertEquals("SENT", statusOfEvent(encounterId));
    }

    @Test
    void tooManyFailuresMakeTheEventDead() throws Exception {
        Clinic clinic = clinicWithCredentials("client-dead");
        SATUSEHAT.failResourceCallsWith(429);
        String encounterId = completedWithNik(clinic);
        jdbc.update("UPDATE t_outbox_event SET attempts = 7, status = 'FAILED', next_attempt_at = now() WHERE aggregate_id = ?::uuid", encounterId);

        worker.poll();

        assertEquals("DEAD", statusOfEvent(encounterId));
        assertEquals(8, attempts(encounterId));
        long callsAfterDeath = SATUSEHAT.resourceCalls();
        worker.poll();
        assertEquals(callsAfterDeath, SATUSEHAT.resourceCalls());
    }

    @Test
    void aValidationErrorGoesDeadAfterOneAttemptWithTheErrorStored() throws Exception {
        Clinic clinic = clinicWithCredentials("client-invalid");
        SATUSEHAT.failResourceCallsWith(400);
        String encounterId = completedWithNik(clinic);

        worker.poll();

        assertEquals("DEAD", statusOfEvent(encounterId));
        assertEquals(1, attempts(encounterId));
        assertTrue(event(encounterId).get("last_error").toString().contains("HTTP 400"));
        assertTrue(event(encounterId).get("last_error").toString().contains("invalid payload"));
        assertEquals(1, SATUSEHAT.resourceCalls());
    }

    @Test
    void anExpiredTokenIsRefreshedOnceAndTheRequestIsResent() throws Exception {
        Clinic clinic = clinicWithCredentials("client-expiry");
        String encounterId = completedWithNik(clinic);
        SATUSEHAT.rejectNextResourceCalls(1);

        worker.poll();

        assertEquals("SENT", statusOfEvent(encounterId));
        assertEquals(List.of("client-expiry", "client-expiry"), SATUSEHAT.clientIdsSeenAtTokenEndpoint());
    }

    @Test
    void reprocessingASentEventCreatesNothingAgain() throws Exception {
        Clinic clinic = clinicWithCredentials("client-replay");
        String encounterId = completedWithNik(clinic);
        worker.poll();
        assertEquals("SENT", statusOfEvent(encounterId));
        SATUSEHAT.reset();
        jdbc.update("UPDATE t_outbox_event SET status = 'PENDING', next_attempt_at = now() WHERE aggregate_id = ?::uuid", encounterId);

        worker.poll();

        assertEquals("SENT", statusOfEvent(encounterId));
        assertEquals(0, SATUSEHAT.count("POST", "/Encounter"));
        assertEquals(0, SATUSEHAT.count("POST", "/Condition"));
        assertEquals(0, SATUSEHAT.count("GET", "/Patient"));
    }

    @Test
    void eachFilledVitalSignIsSentOnceAsAnObservation() throws Exception {
        Clinic clinic = clinicWithCredentials("client-vitals");
        String encounterId = completedWithNik(clinic);
        jdbc.update("""
                INSERT INTO t_vital_sign (id, facility_id, encounter_id, systolic, diastolic, temperature, created_at)
                VALUES (gen_random_uuid(), ?::uuid, ?::uuid, 120, 80, 36.7, now())""", clinic.facilityId(), encounterId);

        worker.poll();

        assertEquals(List.of("GET Patient", "POST Encounter", "POST Condition",
                "POST Observation", "POST Observation", "POST Observation", "PUT Encounter"), resourceCalls());

        SATUSEHAT.reset();
        jdbc.update("UPDATE t_outbox_event SET status = 'PENDING', next_attempt_at = now() WHERE aggregate_id = ?::uuid", encounterId);
        worker.poll();

        assertEquals("SENT", statusOfEvent(encounterId));
        assertEquals(0, SATUSEHAT.count("POST", "/Observation"));
    }

    @Test
    void onlyCodedProceduresAreSentAndOnlyOnce() throws Exception {
        Clinic clinic = clinicWithCredentials("client-procedures");
        List<Map<String, Object>> procedures = new ArrayList<>();
        for (Map<String, Object> service : List.<Map<String, Object>>of(
                Map.of("name", "Chest x-ray", "category", "PROCEDURE", "price", 1000, "icd9Code", "87.44"),
                Map.of("name", "Uncoded care", "category", "PROCEDURE", "price", 1000))) {
            String serviceId = post(201, "/api/v1/services", clinic.admin(), service).path("id").asString();
            procedures.add(Map.of("serviceId", serviceId, "quantity", 1));
        }
        ensureIcd10();
        String encounterId = encounterInConsultation(clinic, patientWithNik(clinic));
        Map<String, Object> note = new HashMap<>(noteBody());
        note.put("procedures", procedures);
        put(200, "/api/v1/encounters/" + encounterId + "/note", clinic.doctor(), note);
        post(200, "/api/v1/encounters/" + encounterId + "/note/sign", clinic.doctor(), null);
        var invoice = invoiceOf(clinic, encounterId).path("invoice");
        post(201, "/api/v1/invoices/" + invoice.path("id").asString() + "/payments", clinic.cashier(),
                Map.of("amount", invoice.path("totalAmount").asLong(), "method", "CASH"));

        worker.poll();

        assertEquals("SENT", statusOfEvent(encounterId));
        assertEquals(1, SATUSEHAT.count("POST", "/Procedure"));
        assertThrows(DataAccessException.class, () -> jdbc.update("""
                UPDATE t_procedure SET quantity = 2
                WHERE note_id = (SELECT id FROM t_clinical_note WHERE encounter_id = ?::uuid)""", encounterId));

        SATUSEHAT.reset();
        jdbc.update("UPDATE t_outbox_event SET status = 'PENDING', next_attempt_at = now() WHERE aggregate_id = ?::uuid", encounterId);
        worker.poll();

        assertEquals("SENT", statusOfEvent(encounterId));
        assertEquals(0, SATUSEHAT.count("POST", "/Procedure"));
    }

    @Test
    void onlyCodedAllergiesAreSentAndOnlyOnce() throws Exception {
        Clinic clinic = clinicWithCredentials("client-allergies");
        String patientId = patientWithNik(clinic);
        String allergies = "/api/v1/patients/" + patientId + "/allergies";
        post(400, allergies, clinic.nurse(), Map.of("substanceText", "gluten", "snomedCode", "89811004"));
        post(201, allergies, clinic.nurse(), Map.of("substanceText", "gluten", "snomedCode", "89811004", "category", "FOOD"));
        post(201, allergies, clinic.nurse(), Map.of("substanceText", "dust"));
        String encounterId = completedEncounter(clinic, patientId);

        worker.poll();

        assertEquals("SENT", statusOfEvent(encounterId));
        assertEquals(1, SATUSEHAT.count("POST", "/AllergyIntolerance"));

        SATUSEHAT.reset();
        jdbc.update("UPDATE t_outbox_event SET status = 'PENDING', next_attempt_at = now() WHERE aggregate_id = ?::uuid", encounterId);
        worker.poll();

        assertEquals("SENT", statusOfEvent(encounterId));
        assertEquals(0, SATUSEHAT.count("POST", "/AllergyIntolerance"));
    }

    @Test
    void dispensedMedicinesWithAKfaCodeAreSentOnce() throws Exception {
        Clinic clinic = clinicWithCredentials("client-medication");
        post(400, "/api/v1/medicines", clinic.pharmacist(), Map.of("name", "Bad code", "unit", "tablet", "kfaCode", "123"));
        String encounterId = dispensedAndPaid(clinic, "tablet");

        worker.poll();

        assertEquals("SENT", statusOfEvent(encounterId));
        assertEquals(1, SATUSEHAT.count("POST", "/MedicationRequest"));
        assertEquals(1, SATUSEHAT.count("POST", "/MedicationDispense"));
        assertMockAcceptsEverythingSent();

        SATUSEHAT.reset();
        jdbc.update("UPDATE t_outbox_event SET status = 'PENDING', next_attempt_at = now() WHERE aggregate_id = ?::uuid", encounterId);
        worker.poll();

        assertEquals("SENT", statusOfEvent(encounterId));
        assertEquals(0, SATUSEHAT.count("POST", "/MedicationRequest"));
        assertEquals(0, SATUSEHAT.count("POST", "/MedicationDispense"));
    }

    @Test
    void aMedicineInAnotherUnitIsSentWithACodedQuantity() throws Exception {
        String encounterId = dispensedAndPaid(clinicWithCredentials("client-syrup"), "botol 60 mL");

        worker.poll();

        assertEquals("SENT", statusOfEvent(encounterId));
        assertEquals(1, SATUSEHAT.count("POST", "/MedicationDispense"));
        assertMockAcceptsEverythingSent();
    }

    String dispensedAndPaid(Clinic clinic, String unit) throws Exception {
        String medicine = stockedMedicine(clinic, 1000, 10);
        put(200, "/api/v1/medicines/" + medicine, clinic.pharmacist(),
                Map.of("name", "Coded medicine", "unit", unit, "kfaCode", "93001019"));
        String encounterId = encounterInPharmacy(clinic, medicine, 3);
        jdbc.update("UPDATE m_patient SET ihs_number = 'P02478375538' WHERE id = (SELECT patient_id FROM t_encounter WHERE id = ?::uuid)",
                encounterId);
        post(200, "/api/v1/encounters/" + encounterId + "/prescription/dispense", clinic.pharmacist(), null);
        var invoice = invoiceOf(clinic, encounterId).path("invoice");
        post(201, "/api/v1/invoices/" + invoice.path("id").asString() + "/payments", clinic.cashier(),
                Map.of("amount", invoice.path("totalAmount").asLong(), "method", "CASH"));
        return encounterId;
    }

    @Test
    void aCompoundIsSentAsOneRequestAndOneDispense() throws Exception {
        Clinic clinic = clinicWithCredentials("client-compound");
        List<String> medicines = new ArrayList<>();
        for (String code : List.of("93001019", "93015993")) {
            String medicine = stockedMedicine(clinic, 1000, 10);
            put(200, "/api/v1/medicines/" + medicine, clinic.pharmacist(), Map.of("name", code, "unit", "tablet", "kfaCode", code));
            medicines.add(medicine);
        }
        ensureIcd10();
        String patientId = patientWithNik(clinic);
        String encounterId = encounterInConsultation(clinic, patientId);
        String base = "/api/v1/encounters/" + encounterId;
        put(200, base + "/note", clinic.doctor(), noteBody());
        Map<String, Object> first = Map.of("medicineId", medicines.get(0), "quantity", 5, "compoundGroup", "A",
                "compoundQuantity", 10, "compoundForm", "CAP");
        put(400, base + "/prescription", clinic.doctor(), Map.of("items",
                List.of(first, Map.of("medicineId", medicines.get(1), "quantity", 5, "compoundGroup", "A"))));
        Map<String, Object> second = new HashMap<>(first);
        second.put("medicineId", medicines.get(1));
        put(200, base + "/prescription", clinic.doctor(), Map.of("items", List.of(first, second)));
        post(200, base + "/note/sign", clinic.doctor(), null);
        post(200, base + "/prescription/dispense", clinic.pharmacist(), null);
        var invoice = invoiceOf(clinic, encounterId).path("invoice");
        post(201, "/api/v1/invoices/" + invoice.path("id").asString() + "/payments", clinic.cashier(),
                Map.of("amount", invoice.path("totalAmount").asLong(), "method", "CASH"));

        worker.poll();

        assertEquals("SENT", statusOfEvent(encounterId));
        assertEquals(1, SATUSEHAT.count("POST", "/MedicationRequest"));
        assertEquals(1, SATUSEHAT.count("POST", "/MedicationDispense"));
        assertMockAcceptsEverythingSent();

        SATUSEHAT.reset();
        jdbc.update("UPDATE t_outbox_event SET status = 'PENDING', next_attempt_at = now() WHERE aggregate_id = ?::uuid", encounterId);
        worker.poll();

        assertEquals(0, SATUSEHAT.count("POST", "/MedicationRequest"));
        assertEquals(0, SATUSEHAT.count("POST", "/MedicationDispense"));
    }

    @Test
    void workersRunningTogetherNeverSendAnEventTwice() throws Exception {
        Clinic clinic = clinicWithCredentials("client-workers");
        List<String> encounters = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            encounters.add(completedWithNik(clinic));
        }
        List<Callable<Integer>> workers = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            workers.add(() -> {
                worker.poll();
                return 0;
            });
        }

        inParallel(workers);

        for (String encounterId : encounters) {
            assertEquals("SENT", statusOfEvent(encounterId));
        }
        assertEquals(3, SATUSEHAT.count("POST", "/Encounter"));
        assertEquals(3, SATUSEHAT.count("POST", "/Condition"));
        assertEquals(3, Collections.frequency(resourceCalls(), "PUT Encounter"), resourceCalls().toString());
    }

    @Test
    void eachFacilitysEventsUseThatFacilitysCredentials() throws Exception {
        Clinic clinicA = clinicWithCredentials("client-a");
        Clinic clinicB = clinicWithCredentials("client-b");
        String eventA = completedWithNik(clinicA);
        String eventB = completedWithNik(clinicB);

        worker.poll();

        assertEquals("SENT", statusOfEvent(eventA));
        assertEquals("SENT", statusOfEvent(eventB));
        assertEquals(Set.of("client-a", "client-b"), Set.copyOf(SATUSEHAT.clientIdsSeenAtTokenEndpoint()));
        assertEquals(2, SATUSEHAT.clientIdsSeenAtTokenEndpoint().size());
        assertNotNull(redis.opsForValue().get("satusehat:token:" + clinicA.facilityId()));
        assertNotNull(redis.opsForValue().get("satusehat:token:" + clinicB.facilityId()));
    }

    @Test
    void missingCredentialsOrNikGoDeadWithAReasonAndWithoutAnyRequest() throws Exception {
        Clinic withoutCredentials = newClinic(10);
        Clinic withoutNik = clinicWithCredentials("client-nonik");
        String noCredentials = completedWithNik(withoutCredentials);
        String noNik = completedEncounter(withoutNik);

        worker.poll();

        assertEquals("DEAD", statusOfEvent(noCredentials));
        assertTrue(event(noCredentials).get("last_error").toString().contains("no SATUSEHAT organization ID"));
        assertEquals("DEAD", statusOfEvent(noNik));
        assertTrue(event(noNik).get("last_error").toString().contains("no NIK"));
        assertEquals(0, SATUSEHAT.resourceCalls());
        assertEquals(1, attempts(noNik));
    }

    @Test
    void anAdminRetryRequeuesOnlyDeadEventsOfTheirOwnFacility() throws Exception {
        Clinic clinic = newClinic(10);
        Clinic other = newClinic(10);
        String encounterId = completedWithNik(clinic);
        worker.poll();
        assertEquals("DEAD", statusOfEvent(encounterId));
        String eventId = event(encounterId).get("id").toString();
        giveCredentials(clinic, "client-retry");

        assertEquals(1, get(200, "/api/v1/outbox-events?status=DEAD", clinic.admin()).path("content").size());
        assertEquals(0, get(200, "/api/v1/outbox-events?status=DEAD", other.admin()).path("content").size());
        post(403, "/api/v1/outbox-events/" + eventId + "/retry", clinic.cashier(), null);
        post(404, "/api/v1/outbox-events/" + eventId + "/retry", other.admin(), null);
        assertEquals("PENDING", post(200, "/api/v1/outbox-events/" + eventId + "/retry", clinic.admin(), null).path("status").asString());
        assertEquals(0, attempts(encounterId));
        post(409, "/api/v1/outbox-events/" + eventId + "/retry", clinic.admin(), null);

        worker.poll();

        assertEquals("SENT", statusOfEvent(encounterId));
        assertEquals(1, SATUSEHAT.count("POST", "/Encounter"));
        post(409, "/api/v1/outbox-events/" + eventId + "/retry", clinic.admin(), null);
    }

    private int eventCount(String encounterId) {
        return jdbc.queryForObject("SELECT count(*) FROM t_outbox_event WHERE aggregate_id = ?::uuid", Integer.class, encounterId);
    }
}
