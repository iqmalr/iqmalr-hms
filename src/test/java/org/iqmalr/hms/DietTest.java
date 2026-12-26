package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DietTest extends ConcurrencyTestSupport {
    @Test
    void kitchenListShowsOccupiedBedsWithTheLatestDietAndFoodAllergies() throws Exception {
        ensureIcd10();
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        String id = "nutritionist" + SEQUENCE.incrementAndGet();
        createUser(clinic.admin(), id, "NUTRITIONIST", clinic.facilityId());
        String nutritionist = login(id);
        String patient = newPatient(clinic);
        post(201, "/api/v1/patients/" + patient + "/allergies", clinic.nurse(), Map.of("substanceText", "shrimp", "category", "FOOD"));
        post(201, "/api/v1/patients/" + patient + "/allergies", clinic.nurse(), Map.of("substanceText", "dust", "category", "ENVIRONMENT"));
        String encounter = admit(clinic, patient);
        String path = "/api/v1/encounters/" + encounter + "/diet-order";

        assertEquals(true, get(200, "/api/v1/diet-list", clinic.nurse()).get(0).path("diet").isNull());
        put(403, path, clinic.nurse(), Map.of("form", "SOFT"));
        put(200, path, clinic.doctor(), Map.of("form", "FASTING"));
        put(200, path, nutritionist, Map.of("form", "SOFT", "instructions", "Low salt"));
        put(409, "/api/v1/encounters/" + encounterInConsultation(clinic) + "/diet-order", nutritionist, Map.of("form", "SOFT"));
        put(404, path, other.doctor(), Map.of("form", "SOFT"));

        JsonNode list = get(200, "/api/v1/diet-list", nutritionist);
        assertEquals(1, list.size());
        assertEquals("SOFT", list.get(0).path("diet").path("form").asString());
        assertEquals("[\"shrimp\"]", list.get(0).path("foodAllergies").toString());
        assertEquals(2, get(200, "/api/v1/encounters/" + encounter + "/diet-orders", clinic.nurse()).size());
        assertEquals(0, get(200, "/api/v1/diet-list", other.nurse()).size());

        put(200, "/api/v1/encounters/" + encounter + "/note", clinic.doctor(), noteBody());
        post(200, "/api/v1/encounters/" + encounter + "/note/sign", clinic.doctor(), null);
        post(200, "/api/v1/admissions/" + encounter + "/discharge", clinic.doctor(), null);
        assertEquals(0, get(200, "/api/v1/diet-list", nutritionist).size());
    }

    private String admit(Clinic clinic, String patient) throws Exception {
        String ward = post(201, "/api/v1/wards", clinic.admin(), Map.of("name", "Ward " + SEQUENCE.incrementAndGet()))
                .path("id").asString();
        String room = post(201, "/api/v1/rooms", clinic.admin(), Map.of("wardId", ward, "name", "Room 1", "careClass", "CLASS_1"))
                .path("id").asString();
        String bed = post(201, "/api/v1/beds", clinic.admin(), Map.of("roomId", room, "code", "A")).path("id").asString();
        String practitioner = jdbc.queryForObject("SELECT practitioner_id::text FROM m_practice_schedule WHERE id = ?::uuid",
                String.class, clinic.scheduleId());
        return post(201, "/api/v1/admissions", clinic.registration(), Map.of("patientId", patient, "bedId", bed,
                "departmentId", clinic.departmentId(), "practitionerId", practitioner)).path("encounterId").asString();
    }
}
