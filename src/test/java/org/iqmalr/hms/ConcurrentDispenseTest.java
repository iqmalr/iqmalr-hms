package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConcurrentDispenseTest extends ConcurrencyTestSupport {
    @Test
    void samePrescriptionDispensedOnceAndStockDropsOnce() throws Exception {
        Clinic clinic = newClinic(5);
        String medicine = stockedMedicine(clinic, 2000, 20);
        String encounterId = encounterInPharmacy(clinic, medicine, 8);
        String path = "/api/v1/encounters/" + encounterId + "/prescription/dispense";
        List<Callable<Integer>> dispenses = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            dispenses.add(() -> statusOf(HttpMethod.POST, path, clinic.pharmacist(), null));
        }

        List<Integer> statuses = inParallel(dispenses);

        assertEquals(1, count(statuses, 200), statuses.toString());
        assertEquals(5, count(statuses, 409), statuses.toString());
        assertEquals(12, stockOnHand(medicine));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM t_stock_movement m JOIN t_stock_batch b ON b.id = m.batch_id
                WHERE b.medicine_id = ?::uuid AND m.type = 'DISPENSE'""", Integer.class, medicine));
    }

    @Test
    void differentPrescriptionsOnOneBatchNeverMakeStockNegative() throws Exception {
        Clinic clinic = newClinic(10);
        String medicine = stockedMedicine(clinic, 2000, 10);
        List<Callable<Integer>> dispenses = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            String path = "/api/v1/encounters/" + encounterInPharmacy(clinic, medicine, 3) + "/prescription/dispense";
            dispenses.add(() -> statusOf(HttpMethod.POST, path, clinic.pharmacist(), null));
        }

        List<Integer> statuses = inParallel(dispenses);

        assertEquals(3, count(statuses, 200), statuses.toString());
        assertEquals(2, count(statuses, 409), statuses.toString());
        assertEquals(1, stockOnHand(medicine));
        assertEquals(0, jdbc.queryForObject("""
                SELECT count(*) FROM t_stock_batch b
                WHERE b.medicine_id = ?::uuid
                  AND b.quantity_on_hand <> (SELECT coalesce(sum(m.quantity), 0) FROM t_stock_movement m WHERE m.batch_id = b.id)""",
                Integer.class, medicine));
    }

    private int stockOnHand(String medicineId) {
        return jdbc.queryForObject("SELECT sum(quantity_on_hand) FROM t_stock_batch WHERE medicine_id = ?::uuid", Integer.class, medicineId);
    }
}
