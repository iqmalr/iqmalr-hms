package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AdmissionTest extends ConcurrencyTestSupport {
    private static final String ADMISSIONS = "/api/v1/admissions";

    @Test
    void concurrentAdmissionsToOneBedKeepOnePatient() throws Exception {
        Clinic clinic = newClinic(20);
        String bed = newBed(clinic);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Map<String, Object> body = admission(clinic, newPatient(clinic), bed);
            tasks.add(() -> statusOf(HttpMethod.POST, ADMISSIONS, clinic.registration(), body));
        }

        List<Integer> statuses = inParallel(tasks);

        assertEquals(1, count(statuses, 201));
        assertEquals(5, count(statuses, 409));
        assertEquals(1, get(200, ADMISSIONS, clinic.nurse()).size());
    }

    @Test
    void admissionOccupiesABedUntilTheEncounterIsCancelled() throws Exception {
        ensureIcd10();
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        String bed = newBed(clinic);
        String secondBed = newBed(clinic);
        String patient = newPatient(clinic);
        String source = newEncounter(clinic, patient);

        Map<String, Object> fromOutpatient = new HashMap<>(admission(clinic, patient, bed));
        fromOutpatient.put("sourceEncounterId", source);
        post(409, ADMISSIONS, clinic.registration(), fromOutpatient);
        assertEquals(0, get(200, ADMISSIONS, clinic.nurse()).size());
        post(200, "/api/v1/encounters/" + source + "/check-in", clinic.nurse(), null);
        post(200, "/api/v1/encounters/" + source + "/call", clinic.doctor(), null);
        post(403, ADMISSIONS, clinic.doctor(), fromOutpatient);
        post(404, ADMISSIONS, other.registration(), fromOutpatient);

        String inpatient = post(201, ADMISSIONS, clinic.registration(), fromOutpatient).path("encounterId").asString();

        JsonNode encounter = get(200, "/api/v1/encounters/" + inpatient, clinic.doctor());
        assertEquals("IMP", encounter.path("type").asString());
        assertEquals("IN_CONSULTATION", encounter.path("status").asString());
        assertEquals(source, encounter.path("sourceEncounterId").asString());
        post(409, ADMISSIONS, clinic.registration(), admission(clinic, patient, secondBed));
        call(409, HttpMethod.DELETE, "/api/v1/beds/" + bed, clinic.admin(), null);
        assertEquals(0, get(200, ADMISSIONS, other.nurse()).size());

        put(200, "/api/v1/encounters/" + inpatient + "/note", clinic.doctor(), noteBody());
        post(200, "/api/v1/encounters/" + inpatient + "/note/sign", clinic.doctor(), null);
        assertEquals("IN_CONSULTATION", stateOf(clinic, inpatient));

        post(200, "/api/v1/encounters/" + inpatient + "/cancel", clinic.registration(), Map.of("reason", "Wrong bed"));
        assertEquals(0, get(200, ADMISSIONS, clinic.nurse()).size());
        post(201, ADMISSIONS, clinic.registration(), admission(clinic, patient, secondBed));
        call(200, HttpMethod.DELETE, "/api/v1/beds/" + bed, clinic.admin(), null);
    }

    @Test
    void transferKeepsHistoryAndDischargeFreesTheBed() throws Exception {
        ensureIcd10();
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        String bed = newBed(clinic);
        String secondBed = newBed(clinic);
        String takenBed = newBed(clinic);
        post(201, ADMISSIONS, clinic.registration(), admission(clinic, newPatient(clinic), takenBed));
        String inpatient = post(201, ADMISSIONS, clinic.registration(), admission(clinic, newPatient(clinic), bed))
                .path("encounterId").asString();
        String base = ADMISSIONS + "/" + inpatient;

        post(409, base + "/transfer", clinic.nurse(), Map.of("bedId", takenBed));
        post(403, base + "/transfer", clinic.cashier(), Map.of("bedId", secondBed));
        post(404, base + "/transfer", other.nurse(), Map.of("bedId", secondBed));
        post(200, base + "/transfer", clinic.nurse(), Map.of("bedId", secondBed));
        JsonNode history = get(200, base + "/beds", clinic.nurse());
        assertEquals(2, history.size());
        assertEquals(bed, history.get(0).path("bedId").asString());
        assertEquals(secondBed, history.get(1).path("bedId").asString());

        post(409, base + "/discharge", clinic.doctor(), null);
        put(200, "/api/v1/encounters/" + inpatient + "/note", clinic.doctor(), noteBody());
        post(200, "/api/v1/encounters/" + inpatient + "/note/sign", clinic.doctor(), null);
        post(403, base + "/discharge", clinic.nurse(), null);
        post(200, base + "/discharge", clinic.doctor(), null);
        assertEquals("BILLING", stateOf(clinic, inpatient));
        assertEquals(1, get(200, ADMISSIONS, clinic.nurse()).size());
        post(409, base + "/transfer", clinic.nurse(), Map.of("bedId", bed));
        post(409, base + "/discharge", clinic.doctor(), null);

        JsonNode invoice = invoiceOf(clinic, inpatient).path("invoice");
        post(201, "/api/v1/invoices/" + invoice.path("id").asString() + "/payments", clinic.cashier(),
                Map.of("amount", invoice.path("totalAmount").asLong(), "method", "CASH"));
        assertEquals("COMPLETED", stateOf(clinic, inpatient));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM t_outbox_event WHERE aggregate_id = ?::uuid",
                Integer.class, inpatient));
    }

    @Test
    void aStayKeepsManyNotesAndVitalSignsThatCannotChange() throws Exception {
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        String inpatient = post(201, ADMISSIONS, clinic.registration(), admission(clinic, newPatient(clinic), newBed(clinic)))
                .path("encounterId").asString();
        String notes = "/api/v1/encounters/" + inpatient + "/progress-notes";

        assertEquals("DOCTOR", post(201, notes, clinic.doctor(), Map.of("assessment", "Stable")).path("authorRole").asString());
        assertEquals("NURSE", post(201, notes, clinic.nurse(), Map.of("objective", "Slept well")).path("authorRole").asString());
        post(400, notes, clinic.nurse(), Map.of("subjective", " "));
        post(403, notes, clinic.registration(), Map.of("plan", "x"));
        post(404, notes, other.nurse(), Map.of("plan", "x"));
        post(409, "/api/v1/encounters/" + newEncounter(clinic) + "/progress-notes", clinic.nurse(), Map.of("plan", "x"));
        assertEquals(2, get(200, notes, clinic.doctor()).size());

        String vitalSigns = "/api/v1/encounters/" + inpatient + "/vital-signs";
        post(201, vitalSigns, clinic.nurse(), Map.of("heartRate", 80));
        post(201, vitalSigns, clinic.nurse(), Map.of("heartRate", 90));
        assertEquals(2, get(200, vitalSigns, clinic.nurse()).size());

        assertThrows(DataAccessException.class,
                () -> jdbc.update("UPDATE t_progress_note SET plan = 'x' WHERE encounter_id = ?::uuid", inpatient));
    }

    private String newBed(Clinic clinic) throws Exception {
        String ward = post(201, "/api/v1/wards", clinic.admin(), Map.of("name", "Ward " + SEQUENCE.incrementAndGet()))
                .path("id").asString();
        String room = post(201, "/api/v1/rooms", clinic.admin(), Map.of("wardId", ward, "name", "Room 1", "careClass", "CLASS_1"))
                .path("id").asString();
        return post(201, "/api/v1/beds", clinic.admin(), Map.of("roomId", room, "code", "A")).path("id").asString();
    }

    private Map<String, Object> admission(Clinic clinic, String patientId, String bedId) {
        String practitioner = jdbc.queryForObject("SELECT practitioner_id::text FROM m_practice_schedule WHERE id = ?::uuid",
                String.class, clinic.scheduleId());
        return Map.of("patientId", patientId, "bedId", bedId, "departmentId", clinic.departmentId(), "practitionerId", practitioner);
    }
}
