package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ServiceOrderTest extends ConcurrencyTestSupport {
    @Test
    void orderIsPerformedChargedResultedAndThenFrozen() throws Exception {
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        jdbc.update("INSERT INTO m_icd10 (code, description) VALUES ('J06.9', 'Acute upper respiratory infection') ON CONFLICT DO NOTHING");
        String lab = post(201, "/api/v1/services", clinic.admin(),
                Map.of("name", "Blood count", "category", "LABORATORY", "price", 50000)).path("id").asString();
        String encounter = post(201, "/api/v1/encounters", clinic.registration(), Map.of(
                "patientId", newPatient(clinic), "scheduleId", clinic.scheduleId(),
                "visitDate", LocalDate.now(ZONE).toString())).path("id").asString();
        post(200, "/api/v1/encounters/" + encounter + "/check-in", clinic.registration(), null);
        String orders = "/api/v1/encounters/" + encounter + "/orders";
        post(409, orders, clinic.doctor(), Map.of("serviceId", lab));
        post(200, "/api/v1/encounters/" + encounter + "/call", clinic.doctor(), null);

        post(403, orders, clinic.nurse(), Map.of("serviceId", lab));
        String order = post(201, orders, clinic.doctor(), Map.of("serviceId", lab)).path("id").asString();
        String dropped = post(201, orders, clinic.doctor(), Map.of("serviceId", lab)).path("id").asString();
        post(404, "/api/v1/orders/" + order + "/perform", other.nurse(), null);
        post(409, "/api/v1/orders/" + order + "/result", clinic.nurse(), Map.of("result", "early"));

        String note = "/api/v1/encounters/" + encounter + "/note";
        put(200, note, clinic.doctor(), Map.of("diagnoses", List.of(Map.of("icd10Code", "J06.9", "primary", true))));
        post(409, note + "/sign", clinic.doctor(), null);

        createUser(clinic.admin(), "lab-" + clinic.facilityId().substring(0, 8), "LAB", clinic.facilityId());
        String lab1 = login("lab-" + clinic.facilityId().substring(0, 8));
        String xray = post(201, "/api/v1/services", clinic.admin(),
                Map.of("name", "Chest x-ray", "category", "RADIOLOGY", "price", 90000)).path("id").asString();
        String scan = post(201, orders, clinic.doctor(), Map.of("serviceId", xray)).path("id").asString();
        post(403, "/api/v1/orders/" + scan + "/perform", lab1, null);
        post(200, "/api/v1/orders/" + scan + "/cancel", clinic.doctor(), Map.of("reason", "Not needed"));
        post(400, "/api/v1/orders/" + order + "/perform", lab1, null);
        assertEquals(2, get(200, "/api/v1/lab-orders", lab1).size());
        post(200, "/api/v1/orders/" + order + "/perform", lab1, Map.of("specimen", "Venous blood"));
        post(200, "/api/v1/orders/" + dropped + "/cancel", clinic.doctor(), Map.of("reason", "Duplicate"));
        post(200, note + "/sign", clinic.doctor(), null);

        JsonNode invoice = get(200, "/api/v1/encounters/" + encounter + "/invoice", clinic.cashier());
        assertEquals(60000, invoice.path("invoice").path("totalAmount").asInt());

        post(200, "/api/v1/orders/" + order + "/result", clinic.nurse(), Map.of("result", "Hb 14"));
        post(200, "/api/v1/orders/" + order + "/result", lab1, Map.of("result", "Hb 13"));
        post(403, "/api/v1/orders/" + order + "/validate", lab1, null);
        post(200, "/api/v1/orders/" + order + "/validate", clinic.doctor(), null);
        post(409, "/api/v1/orders/" + order + "/result", clinic.nurse(), Map.of("result", "Hb 9"));
        assertEquals(60000, get(200, "/api/v1/encounters/" + encounter + "/invoice", clinic.cashier())
                .path("invoice").path("totalAmount").asInt());
        assertThrows(DataAccessException.class,
                () -> jdbc.update("UPDATE t_service_order SET result = 'x' WHERE id = ?::uuid", order));
        assertEquals(3, get(200, orders, clinic.doctor()).size());
    }

    @Test
    void radiologyIsPerformedReportedByADoctorAndFrozenOnValidation() throws Exception {
        Clinic clinic = newClinic(5);
        String xray = post(201, "/api/v1/services", clinic.admin(),
                Map.of("name", "Chest x-ray", "category", "RADIOLOGY", "price", 90000)).path("id").asString();
        String lab = post(201, "/api/v1/services", clinic.admin(),
                Map.of("name", "Blood count", "category", "LABORATORY", "price", 50000)).path("id").asString();
        String username = "rad-" + clinic.facilityId().substring(0, 8);
        createUser(clinic.admin(), username, "RADIOLOGY", clinic.facilityId());
        String radiographer = login(username);
        String orders = "/api/v1/encounters/" + encounterInConsultation(clinic) + "/orders";

        JsonNode scan = post(201, orders, clinic.doctor(), Map.of("serviceId", xray));
        JsonNode second = post(201, orders, clinic.doctor(), Map.of("serviceId", xray));
        String blood = post(201, orders, clinic.doctor(), Map.of("serviceId", lab)).path("id").asString();
        assertEquals(12, scan.path("accessionNumber").asString().length());
        assertNotEquals(scan.path("accessionNumber").asString(), second.path("accessionNumber").asString());
        String order = "/api/v1/orders/" + scan.path("id").asString();

        assertEquals(2, get(200, "/api/v1/radiology-orders", radiographer).size());
        post(403, "/api/v1/orders/" + blood + "/perform", radiographer, Map.of("specimen", "Blood"));
        post(200, order + "/perform", radiographer, null);
        Map<String, String> report = Map.of("result", "Clear lung fields", "impression", "Normal chest");
        post(403, order + "/result", radiographer, report);
        post(400, order + "/result", clinic.doctor(), Map.of("result", "Clear lung fields"));
        post(200, order + "/result", clinic.doctor(), report);
        post(200, order + "/result", clinic.doctor(), report);
        post(200, order + "/validate", clinic.doctor(), null);
        post(409, order + "/result", clinic.doctor(), report);
        assertThrows(DataAccessException.class,
                () -> jdbc.update("UPDATE t_service_order SET impression = 'x' WHERE id = ?::uuid", scan.path("id").asString()));
    }
}
