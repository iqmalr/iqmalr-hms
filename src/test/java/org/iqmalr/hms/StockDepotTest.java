package org.iqmalr.hms;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StockDepotTest extends ConcurrencyTestSupport {
    @Test
    void stockMovesBetweenDepotsAndIsDispensedOnlyFromTheChosenOne() throws Exception {
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        String medicine = stockedMedicine(clinic, 1000, 10);
        String main = get(200, "/api/v1/stock/batches?medicineId=" + medicine, clinic.pharmacist()).get(0).path("id").asString();
        String depot = post(201, "/api/v1/stock/depots", clinic.pharmacist(), Map.of("name", "Emergency")).path("id").asString();
        String encounter = encounterInPharmacy(clinic, medicine, 3);
        String dispense = "/api/v1/encounters/" + encounter + "/prescription/dispense?depotId=" + depot;
        String transfer = "/api/v1/stock/batches/" + main + "/transfer";

        post(409, dispense, clinic.pharmacist(), null);
        post(409, transfer, clinic.pharmacist(), move(depot, 11));
        post(400, transfer, clinic.pharmacist(), move(null, 1));
        post(404, transfer, other.pharmacist(), move(depot, 1));
        String moved = post(200, transfer, clinic.pharmacist(), move(depot, 4)).path("id").asString();
        post(200, transfer, clinic.pharmacist(), move(depot, 1));
        post(200, dispense, clinic.pharmacist(), null);

        assertEquals(5, onHand(main));
        assertEquals(2, onHand(moved));
        post(200, "/api/v1/stock/batches/" + moved + "/transfer", clinic.pharmacist(), move(null, 2));
        assertEquals(7, onHand(main));
    }

    private int onHand(String batch) {
        return jdbc.queryForObject("SELECT quantity_on_hand FROM t_stock_batch WHERE id = ?::uuid", Integer.class, batch);
    }

    private static Map<String, Object> move(String depot, int quantity) {
        Map<String, Object> body = new HashMap<>();
        body.put("depotId", depot);
        body.put("quantity", quantity);
        return body;
    }
}
