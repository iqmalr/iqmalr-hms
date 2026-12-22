package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MedicalRecordAcceptanceTest extends ConcurrencyTestSupport {
    static String note(String encounterId) {
        return "/api/v1/encounters/" + encounterId + "/note";
    }

    Map<String, Object> noteWith(List<Map<String, Object>> diagnoses) {
        return Map.of("subjective", "Cough", "assessment", "URI", "diagnoses", diagnoses, "procedures", List.of());
    }

    Map<String, Object> diagnosis(String code, boolean primary) {
        return Map.of("icd10Code", code, "primary", primary);
    }

    @Test
    void onlyTheEncountersDoctorCanWriteOrSignTheNote() throws Exception {
        Clinic clinic = newClinic(5);
        ensureIcd10();
        post(201, "/api/v1/users", clinic.admin(), Map.of("username", "doctor-two-" + clinic.facilityId(), "password", PASSWORD,
                "roles", List.of("DOCTOR"), "facilityIds", List.of(clinic.facilityId())));
        String otherDoctor = login("doctor-two-" + clinic.facilityId());
        String encounterId = encounterInConsultation(clinic);

        put(403, note(encounterId), otherDoctor, noteBody());
        put(200, note(encounterId), clinic.doctor(), noteBody());
        post(403, note(encounterId) + "/sign", otherDoctor, null);
        post(403, note(encounterId) + "/addenda", clinic.nurse(), Map.of("text", "x"));
        assertEquals("DRAFT", get(200, note(encounterId), clinic.doctor()).path("note").path("status").asString());
    }

    @Test
    void theNoteCannotBeWrittenBeforeOrAfterTheConsultation() throws Exception {
        Clinic clinic = newClinic(5);
        ensureIcd10();
        String encounterId = newEncounter(clinic);
        put(409, note(encounterId), clinic.doctor(), noteBody());

        post(200, "/api/v1/encounters/" + encounterId + "/check-in", clinic.nurse(), null);
        put(409, note(encounterId), clinic.doctor(), noteBody());

        post(200, "/api/v1/encounters/" + encounterId + "/call", clinic.doctor(), null);
        get(404, note(encounterId), clinic.doctor());
        post(404, note(encounterId) + "/sign", clinic.doctor(), null);
    }

    @Test
    void signingNeedsExactlyOnePrimaryDiagnosisFromTheCatalog() throws Exception {
        Clinic clinic = newClinic(5);
        ensureIcd10();
        jdbc.update("INSERT INTO m_icd10 (code, description) VALUES ('K30', 'Dyspepsia') ON CONFLICT DO NOTHING");
        String encounterId = encounterInConsultation(clinic);

        put(400, note(encounterId), clinic.doctor(), noteWith(List.of(diagnosis("J06.9", true), diagnosis("K30", true))));
        put(400, note(encounterId), clinic.doctor(), noteWith(List.of(diagnosis("J06.9", true), diagnosis("J06.9", false))));
        put(400, note(encounterId), clinic.doctor(), noteWith(List.of(diagnosis("Z99.99", true))));

        put(200, note(encounterId), clinic.doctor(), noteWith(List.of()));
        post(409, note(encounterId) + "/sign", clinic.doctor(), null);
        put(200, note(encounterId), clinic.doctor(), noteWith(List.of(diagnosis("K30", false))));
        post(409, note(encounterId) + "/sign", clinic.doctor(), null);
        assertEquals("IN_CONSULTATION", stateOf(clinic, encounterId));

        put(200, note(encounterId), clinic.doctor(), noteWith(List.of(diagnosis("K30", false), diagnosis("J06.9", true))));
        assertEquals("SIGNED", post(200, note(encounterId) + "/sign", clinic.doctor(), null).path("note").path("status").asString());
    }

    @Test
    void aSignedNoteRejectsEveryChangeInTheServiceAndTheDatabase() throws Exception {
        Clinic clinic = newClinic(5);
        String procedure = post(201, "/api/v1/services", clinic.admin(), Map.of("name", "Wound care", "category", "PROCEDURE", "price", 50000))
                .path("id").asString();
        ensureIcd10();
        String encounterId = encounterInConsultation(clinic);
        put(200, note(encounterId), clinic.doctor(), Map.of("subjective", "Cut", "assessment", "Wound",
                "diagnoses", List.of(diagnosis("J06.9", true)), "procedures", List.of(Map.of("serviceId", procedure, "quantity", 2))));
        post(200, note(encounterId) + "/sign", clinic.doctor(), null);
        JsonNode signed = get(200, note(encounterId), clinic.doctor());
        String noteId = signed.path("note").path("id").asString();
        String diagnosisId = signed.path("diagnoses").path(0).path("id").asString();
        String procedureId = signed.path("procedures").path(0).path("id").asString();

        put(409, note(encounterId), clinic.doctor(), noteBody());
        post(409, note(encounterId) + "/sign", clinic.doctor(), null);

        assertThrows(Exception.class, () -> jdbc.update("UPDATE t_clinical_note SET assessment = 'x' WHERE id = ?::uuid", noteId));
        assertThrows(Exception.class, () -> jdbc.update("DELETE FROM t_clinical_note WHERE id = ?::uuid", noteId));
        assertThrows(Exception.class, () -> jdbc.update("UPDATE t_diagnosis SET is_primary = false WHERE id = ?::uuid", diagnosisId));
        assertThrows(Exception.class, () -> jdbc.update("DELETE FROM t_diagnosis WHERE id = ?::uuid", diagnosisId));
        assertThrows(Exception.class, () -> jdbc.update("UPDATE t_procedure SET quantity = 9 WHERE id = ?::uuid", procedureId));
        assertThrows(Exception.class, () -> jdbc.update("DELETE FROM t_procedure WHERE id = ?::uuid", procedureId));
        assertEquals("Wound", get(200, note(encounterId), clinic.doctor()).path("note").path("assessment").asString());
    }

    @Test
    void anAddendumIsAddedAfterSigningAndIsPermanent() throws Exception {
        Clinic clinic = newClinic(5);
        ensureIcd10();
        String encounterId = encounterInConsultation(clinic);
        put(200, note(encounterId), clinic.doctor(), noteBody());
        post(409, note(encounterId) + "/addenda", clinic.doctor(), Map.of("text", "Too early"));
        post(200, note(encounterId) + "/sign", clinic.doctor(), null);

        String addendumId = post(201, note(encounterId) + "/addenda", clinic.doctor(), Map.of("text", "Called back")).path("id").asString();
        post(400, note(encounterId) + "/addenda", clinic.doctor(), Map.of("text", ""));

        assertThrows(Exception.class, () -> jdbc.update("UPDATE t_clinical_note_addendum SET text = 'x' WHERE id = ?::uuid", addendumId));
        assertThrows(Exception.class, () -> jdbc.update("DELETE FROM t_clinical_note_addendum WHERE id = ?::uuid", addendumId));
        assertEquals(1, get(200, note(encounterId), clinic.doctor()).path("addenda").size());
    }

    @Test
    void signingWithoutAPrescriptionMovesTheEncounterToBillingWithAnInvoice() throws Exception {
        Clinic clinic = newClinic(5);
        String encounterId = encounterInBilling(clinic);

        assertEquals("BILLING", stateOf(clinic, encounterId));
        assertEquals(1, invoiceOf(clinic, encounterId).path("items").size());
    }

    @Test
    void aFailedEncounterTransitionLeavesTheNoteADraft() throws Exception {
        Clinic clinic = newClinic(5);
        ensureIcd10();
        String encounterId = encounterInConsultation(clinic);
        put(200, note(encounterId), clinic.doctor(), noteBody());
        String feeId = null;
        for (JsonNode service : get(200, "/api/v1/services", clinic.admin())) {
            if ("REGISTRATION".equals(service.path("category").asString())) {
                feeId = service.path("id").asString();
            }
        }
        call(200, HttpMethod.DELETE, "/api/v1/services/" + feeId, clinic.admin(), null);

        post(409, note(encounterId) + "/sign", clinic.doctor(), null);

        assertEquals("DRAFT", get(200, note(encounterId), clinic.doctor()).path("note").path("status").asString());
        assertEquals("IN_CONSULTATION", stateOf(clinic, encounterId));
        post(201, "/api/v1/services", clinic.admin(), Map.of("name", "Registration fee 2", "category", "REGISTRATION", "price", 10000));
        post(200, note(encounterId) + "/sign", clinic.doctor(), null);
        assertEquals("BILLING", stateOf(clinic, encounterId));
    }

    @Test
    void readingANoteOrItsHistoryWritesAnAuditEntryAndCashiersCannotRead() throws Exception {
        Clinic clinic = newClinic(5);
        ensureIcd10();
        String encounterId = encounterInConsultation(clinic);
        put(200, note(encounterId), clinic.doctor(), noteBody());
        String noteId = get(200, note(encounterId), clinic.doctor()).path("note").path("id").asString();
        String patientId = get(200, "/api/v1/encounters/" + encounterId, clinic.doctor()).path("patientId").asString();

        assertEquals(1, auditCount("ClinicalNote", noteId, patientId));
        get(200, note(encounterId), clinic.nurse());
        assertEquals(2, auditCount("ClinicalNote", noteId, patientId));

        get(200, "/api/v1/patients/" + patientId + "/notes", clinic.doctor());
        assertEquals(1, auditCount("PatientHistory", patientId, patientId));
        get(403, note(encounterId), clinic.cashier());
        get(403, "/api/v1/patients/" + patientId + "/notes", clinic.nurse());
    }

    @Test
    void anotherFacilitysDoctorReadsOnlySignedNotesAndCannotChangeThem() throws Exception {
        Clinic clinicA = newClinic(5);
        Clinic clinicB = newClinic(5);
        ensureIcd10();
        String encounterId = encounterInConsultation(clinicA);
        String patientId = get(200, "/api/v1/encounters/" + encounterId, clinicA.doctor()).path("patientId").asString();
        put(200, note(encounterId), clinicA.doctor(), noteBody());
        assertEquals(0, get(200, "/api/v1/patients/" + patientId + "/notes", clinicB.doctor()).size());

        post(200, note(encounterId) + "/sign", clinicA.doctor(), null);

        assertEquals(1, get(200, "/api/v1/patients/" + patientId + "/notes", clinicB.doctor()).size());
        put(404, note(encounterId), clinicB.doctor(), noteBody());
        post(404, note(encounterId) + "/sign", clinicB.doctor(), null);
        post(404, note(encounterId) + "/addenda", clinicB.doctor(), Map.of("text", "x"));
        get(404, note(encounterId), clinicB.doctor());
    }

    @Test
    void vitalSignsAreRecordedOnlyWhileWaitingOrInConsultationWithinRange() throws Exception {
        Clinic clinic = newClinic(5);
        String encounterId = newEncounter(clinic);
        String vitals = "/api/v1/encounters/" + encounterId + "/vital-signs";
        Map<String, Object> reading = Map.of("systolic", 120, "diastolic", 80, "temperature", 36.7);

        post(409, vitals, clinic.nurse(), reading);
        post(200, "/api/v1/encounters/" + encounterId + "/check-in", clinic.nurse(), null);
        post(201, vitals, clinic.nurse(), reading);
        post(400, vitals, clinic.nurse(), Map.of("temperature", 60));
        post(403, vitals, clinic.cashier(), reading);
        post(200, "/api/v1/encounters/" + encounterId + "/call", clinic.doctor(), null);
        post(201, vitals, clinic.doctor(), reading);
        assertEquals(2, get(200, vitals, clinic.doctor()).size());

        post(200, "/api/v1/encounters/" + encounterId + "/cancel", clinic.registration(), Map.of("reason", "Left"));
        post(409, vitals, clinic.nurse(), reading);
    }

    private long auditCount(String entityType, String entityId, String patientId) {
        return jdbc.queryForObject("SELECT count(*) FROM t_audit_log WHERE action = 'READ' AND entity_type = ? AND entity_id = ? AND patient_id = ?::uuid",
                Long.class, entityType, entityId, patientId);
    }
}
