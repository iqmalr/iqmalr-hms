package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
