package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProcurementTest extends ConcurrencyTestSupport {
    private static final String ORDERS = "/api/v1/purchase-orders";

    @Test
    void goodsReceivedAgainstAPurchaseOrderEnterStockUpToTheOrderedQuantity() throws Exception {
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        String supplier = post(201, "/api/v1/suppliers", clinic.pharmacist(), Map.of("name", "PT Farma")).path("id").asString();
        post(409, "/api/v1/suppliers", clinic.pharmacist(), Map.of("name", "PT Farma"));
        String medicine = post(201, "/api/v1/medicines", clinic.pharmacist(),
                Map.of("name", "Medicine " + SEQUENCE.incrementAndGet(), "unit", "tablet")).path("id").asString();
        Map<String, Object> line = Map.of("medicineId", medicine, "quantity", 10, "unitPrice", 500);
        Map<String, Object> body = Map.of("supplierId", supplier, "items", List.of(line));

        post(403, ORDERS, clinic.nurse(), body);
        post(404, ORDERS, other.pharmacist(), body);
        post(400, ORDERS, clinic.pharmacist(), Map.of("supplierId", supplier, "items", List.of(line, line)));
        String order = post(201, ORDERS, clinic.pharmacist(), body).path("order").path("id").asString();
        String receipts = ORDERS + "/" + order + "/receipts";

        post(404, receipts, other.pharmacist(), receipt(medicine, 1));
        assertEquals("ORDERED", post(201, receipts, clinic.pharmacist(), receipt(medicine, 4)).path("order").path("status").asString());
        post(409, receipts, clinic.pharmacist(), receipt(medicine, 7));
        assertEquals("RECEIVED", post(201, receipts, clinic.pharmacist(), receipt(medicine, 6)).path("order").path("status").asString());
        post(409, ORDERS + "/" + order + "/cancel", clinic.pharmacist(), null);

        JsonNode batch = get(200, "/api/v1/stock/batches?medicineId=" + medicine, clinic.pharmacist()).get(0);
        assertEquals(10, batch.path("quantityOnHand").asInt());
        assertEquals(order, get(200, "/api/v1/stock/batches/" + batch.path("id").asString() + "/movements", clinic.pharmacist())
                .get(0).path("reference").asString());
        assertEquals(10, get(200, ORDERS, clinic.pharmacist()).get(0).path("items").get(0).path("receivedQuantity").asInt());
        assertEquals(0, get(200, ORDERS, other.pharmacist()).size());
    }

    private static Map<String, Object> receipt(String medicine, int quantity) {
        return Map.of("medicineId", medicine, "batchNumber", "PO-1",
                "expiryDate", LocalDate.now(ZONE).plusDays(90).toString(), "quantity", quantity);
    }
}
