package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EmergencyRegistrationTest extends ConcurrencyTestSupport {
    private static final String EMERGENCIES = "/api/v1/emergency-encounters";

    @Test
    void anUnidentifiedVisitIsMergedIntoTheRealPatientWithItsSignedNote() throws Exception {
        ensureIcd10();
        Clinic clinic = newClinic(5);
        Map<String, Object> unidentified = Map.of("unidentified", Map.of("sex", "MALE", "estimatedAge", 40),
                "departmentId", clinic.departmentId(), "practitionerId", doctorOf(clinic));

        post(403, EMERGENCIES, clinic.cashier(), unidentified);
        post(400, EMERGENCIES, clinic.registration(), Map.of("departmentId", clinic.departmentId(), "practitionerId", doctorOf(clinic)));
        JsonNode encounter = post(201, EMERGENCIES, clinic.nurse(), unidentified);
        assertEquals("EMER", encounter.path("type").asString());
        assertEquals("REGISTERED", encounter.path("status").asString());

        String encounterId = encounter.path("id").asString();
        String unknown = encounter.path("patientId").asString();
        String base = "/api/v1/encounters/" + encounterId;
        post(200, base + "/call", clinic.doctor(), null);
        put(200, base + "/note", clinic.doctor(), noteBody());
        post(200, base + "/note/sign", clinic.doctor(), null);
        assertEquals("BILLING", stateOf(clinic, encounterId));

        String real = newPatient(clinic);
        String merge = "/api/v1/patients/" + unknown + "/merge";
        post(409, "/api/v1/patients/" + real + "/merge", clinic.registration(), Map.of("targetPatientId", unknown));
        post(403, merge, clinic.nurse(), Map.of("targetPatientId", real));
        post(200, merge, clinic.registration(), Map.of("targetPatientId", real));

        assertEquals(real, get(200, base, clinic.doctor()).path("patientId").asString());
        assertEquals(real, invoiceOf(clinic, encounterId).path("invoice").path("patientId").asString());
        assertEquals(real, jdbc.queryForObject("SELECT patient_id::text FROM t_clinical_note WHERE encounter_id = ?::uuid",
                String.class, encounterId));
        get(404, "/api/v1/patients/" + unknown, clinic.registration());
        assertThrows(DataAccessException.class,
                () -> jdbc.update("UPDATE t_clinical_note SET plan = 'x' WHERE encounter_id = ?::uuid", encounterId));
    }

    @Test
    void onePatientKeepsOneOpenEmergencyVisit() throws Exception {
        Clinic clinic = newClinic(5);
        Map<String, Object> body = Map.of("patientId", newPatient(clinic),
                "departmentId", clinic.departmentId(), "practitionerId", doctorOf(clinic));
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            tasks.add(() -> statusOf(HttpMethod.POST, EMERGENCIES, clinic.registration(), body));
        }

        List<Integer> statuses = inParallel(tasks);

        assertEquals(1, count(statuses, 201));
        assertEquals(3, count(statuses, 409));
    }

    @Test
    void triageOrdersTheBoardAndAnEmergencyPatientCanBeAdmitted() throws Exception {
        Clinic clinic = newClinic(5);
        String patient = newPatient(clinic);
        String mild = emergency(clinic, newPatient(clinic));
        String severe = emergency(clinic, patient);
        String base = "/api/v1/encounters/" + severe;

        post(403, base + "/triage", clinic.registration(), triage("RED"));
        post(409, "/api/v1/encounters/" + newEncounter(clinic) + "/triage", clinic.nurse(), triage("RED"));
        post(201, "/api/v1/encounters/" + mild + "/triage", clinic.nurse(), triage("GREEN"));
        post(201, base + "/triage", clinic.nurse(), triage("YELLOW"));
        post(201, base + "/triage", clinic.doctor(), triage("RED"));
        post(201, base + "/vital-signs", clinic.nurse(), Map.of("heartRate", 130));
        post(201, base + "/progress-notes", clinic.nurse(), Map.of("objective", "Restless"));
        assertEquals(2, get(200, base + "/triage", clinic.nurse()).size());
        JsonNode board = get(200, EMERGENCIES, clinic.registration());
        assertEquals(severe, board.get(0).path("encounter").path("id").asString());
        assertEquals("RED", board.get(0).path("level").asString());
        assertEquals(mild, board.get(1).path("encounter").path("id").asString());
        assertThrows(DataAccessException.class,
                () -> jdbc.update("UPDATE t_triage SET level = 'GREEN' WHERE encounter_id = ?::uuid", severe));

        String ward = post(201, "/api/v1/wards", clinic.admin(), Map.of("name", "ICU")).path("id").asString();
        String room = post(201, "/api/v1/rooms", clinic.admin(), Map.of("wardId", ward, "name", "Room 1", "careClass", "CLASS_1"))
                .path("id").asString();
        String bed = post(201, "/api/v1/beds", clinic.admin(), Map.of("roomId", room, "code", "A")).path("id").asString();
        Map<String, Object> admission = Map.of("patientId", patient, "bedId", bed, "departmentId", clinic.departmentId(),
                "practitionerId", doctorOf(clinic), "sourceEncounterId", severe);
        post(409, "/api/v1/admissions", clinic.registration(), admission);
        post(200, base + "/call", clinic.doctor(), null);
        String inpatient = post(201, "/api/v1/admissions", clinic.registration(), admission).path("encounterId").asString();
        assertEquals(severe, get(200, "/api/v1/encounters/" + inpatient, clinic.doctor()).path("sourceEncounterId").asString());

        ensureIcd10();
        put(200, base + "/note", clinic.doctor(), noteBody());
        post(200, base + "/note/sign", clinic.doctor(), null);
        String stay = "/api/v1/encounters/" + inpatient;
        put(200, stay + "/note", clinic.doctor(), noteBody());
        post(200, stay + "/note/sign", clinic.doctor(), null);
        post(200, "/api/v1/admissions/" + inpatient + "/discharge", clinic.doctor(), null);
        JsonNode claim = get(200, stay + "/claim-data", clinic.cashier());
        assertEquals(severe, claim.path("sourceEncounterId").asString());
        assertEquals(1, claim.path("diagnoses").size());
        assertEquals(claim.path("charges").valueStream().mapToLong(item -> item.path("amount").asLong()).sum(),
                claim.path("totalCharges").asLong());
        get(409, base + "/claim-data", clinic.cashier());
    }

    private String emergency(Clinic clinic, String patientId) throws Exception {
        return post(201, EMERGENCIES, clinic.registration(), Map.of("patientId", patientId,
                "departmentId", clinic.departmentId(), "practitionerId", doctorOf(clinic))).path("id").asString();
    }

    private static Map<String, Object> triage(String level) {
        return Map.of("level", level, "arrivalMode", "AMBULANCE", "referred", false, "chiefComplaint", "Chest pain");
    }

    private String doctorOf(Clinic clinic) {
        return jdbc.queryForObject("SELECT practitioner_id::text FROM m_practice_schedule WHERE id = ?::uuid",
                String.class, clinic.scheduleId());
    }
}
