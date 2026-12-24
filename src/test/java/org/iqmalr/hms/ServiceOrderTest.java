package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

        post(200, "/api/v1/orders/" + order + "/perform", clinic.nurse(), null);
        post(200, "/api/v1/orders/" + dropped + "/cancel", clinic.doctor(), Map.of("reason", "Duplicate"));
        post(200, note + "/sign", clinic.doctor(), null);

        JsonNode invoice = get(200, "/api/v1/encounters/" + encounter + "/invoice", clinic.cashier());
        assertEquals(60000, invoice.path("invoice").path("totalAmount").asInt());

        post(200, "/api/v1/orders/" + order + "/result", clinic.nurse(), Map.of("result", "Hb 14"));
        post(409, "/api/v1/orders/" + order + "/result", clinic.nurse(), Map.of("result", "Hb 9"));
        assertThrows(DataAccessException.class,
                () -> jdbc.update("UPDATE t_service_order SET result = 'x' WHERE id = ?::uuid", order));
        assertEquals(2, get(200, orders, clinic.doctor()).size());
    }
}
