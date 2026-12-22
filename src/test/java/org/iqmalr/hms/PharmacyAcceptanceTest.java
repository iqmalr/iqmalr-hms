package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PharmacyAcceptanceTest extends ConcurrencyTestSupport {
    String medicine(Clinic clinic) throws Exception {
        String id = post(201, "/api/v1/medicines", clinic.pharmacist(),
                Map.of("name", "Medicine " + SEQUENCE.incrementAndGet(), "unit", "tablet")).path("id").asString();
        put(200, "/api/v1/medicines/" + id + "/price", clinic.pharmacist(), Map.of("price", 1000));
        return id;
    }

    String receive(Clinic clinic, String medicineId, int daysToExpiry, int quantity) throws Exception {
        return post(201, "/api/v1/stock/receive", clinic.pharmacist(), Map.of("medicineId", medicineId,
                "batchNumber", "B-" + SEQUENCE.incrementAndGet(), "expiryDate", LocalDate.now(ZONE).plusDays(daysToExpiry).toString(),
                "quantity", quantity)).path("id").asString();
    }

    void expire(String batchId) {
        jdbc.update("UPDATE t_stock_batch SET expiry_date = ? WHERE id = ?::uuid", LocalDate.now(ZONE).minusDays(1), batchId);
    }

    int onHand(String batchId) {
        return jdbc.queryForObject("SELECT quantity_on_hand FROM t_stock_batch WHERE id = ?::uuid", Integer.class, batchId);
    }

    int movements(String batchId, String type) {
        return jdbc.queryForObject("SELECT count(*) FROM t_stock_movement WHERE batch_id = ?::uuid AND type = ?", Integer.class, batchId, type);
    }

    Map<String, Object> item(String medicineId, int quantity) {
        return Map.of("medicineId", medicineId, "quantity", quantity, "instructions", "3x1");
    }

    String encounterWithPrescription(Clinic clinic, List<Map<String, Object>> items) throws Exception {
        ensureIcd10();
        String encounterId = encounterInConsultation(clinic);
        String base = "/api/v1/encounters/" + encounterId;
        put(200, base + "/note", clinic.doctor(), noteBody());
        put(200, base + "/prescription", clinic.doctor(), Map.of("items", items));
        post(200, base + "/note/sign", clinic.doctor(), null);
        assertEquals("PHARMACY", stateOf(clinic, encounterId));
        return encounterId;
    }

    String dispensePath(String encounterId) {
        return "/api/v1/encounters/" + encounterId + "/prescription/dispense";
    }

    @Test
    void stockIsTakenFromTheEarliestExpiringBatchAndMayCrossBatches() throws Exception {
        Clinic clinic = newClinic(5);
        String medicine = medicine(clinic);
        String later = receive(clinic, medicine, 90, 10);
        String earlier = receive(clinic, medicine, 30, 5);
        String encounterId = encounterWithPrescription(clinic, List.of(item(medicine, 8)));

        post(200, dispensePath(encounterId), clinic.pharmacist(), null);

        assertEquals(0, onHand(earlier));
        assertEquals(7, onHand(later));
        assertEquals("BILLING", stateOf(clinic, encounterId));
    }

    @Test
    void anExpiredBatchIsNeverUsedEvenWhenItIsTheOnlyStock() throws Exception {
        Clinic clinic = newClinic(5);
        String medicine = medicine(clinic);
        String expired = receive(clinic, medicine, 5, 20);
        String encounterId = encounterWithPrescription(clinic, List.of(item(medicine, 3)));
        expire(expired);

        post(409, dispensePath(encounterId), clinic.pharmacist(), null);

        assertEquals(20, onHand(expired));
        assertEquals(0, movements(expired, "DISPENSE"));
        assertEquals("PHARMACY", stateOf(clinic, encounterId));
    }

    @Test
    void anExpiredBatchIsSkippedWhenFreshStockExists() throws Exception {
        Clinic clinic = newClinic(5);
        String medicine = medicine(clinic);
        String expired = receive(clinic, medicine, 5, 5);
        String fresh = receive(clinic, medicine, 60, 10);
        String encounterId = encounterWithPrescription(clinic, List.of(item(medicine, 8)));
        expire(expired);

        post(200, dispensePath(encounterId), clinic.pharmacist(), null);

        assertEquals(5, onHand(expired));
        assertEquals(2, onHand(fresh));
    }

    @Test
    void aDispenseWithOneItemShortChangesNoBatchAndNoState() throws Exception {
        Clinic clinic = newClinic(5);
        String plenty = medicine(clinic);
        String scarce = medicine(clinic);
        String plentyBatch = receive(clinic, plenty, 60, 10);
        String scarceBatch = receive(clinic, scarce, 60, 2);
        String encounterId = encounterWithPrescription(clinic, List.of(item(plenty, 4), item(scarce, 3)));

        post(409, dispensePath(encounterId), clinic.pharmacist(), null);

        assertEquals(10, onHand(plentyBatch));
        assertEquals(2, onHand(scarceBatch));
        assertEquals(0, movements(plentyBatch, "DISPENSE"));
        assertEquals("PHARMACY", stateOf(clinic, encounterId));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM t_dispense_item WHERE batch_id = ?::uuid", Integer.class, plentyBatch));
        assertEquals(0, get(200, "/api/v1/encounters/" + encounterId + "/prescription", clinic.pharmacist()).path("dispensed").size());
        assertEquals(true, jdbc.queryForObject("SELECT dispensed_at IS NULL FROM t_prescription WHERE encounter_id = ?::uuid", Boolean.class, encounterId));
    }

    @Test
    void everyBatchsMovementsSumToItsQuantityAfterMixedOperations() throws Exception {
        Clinic clinic = newClinic(5);
        String medicine = medicine(clinic);
        String batch = receive(clinic, medicine, 60, 20);
        post(201, "/api/v1/stock/receive", clinic.pharmacist(), Map.of("medicineId", medicine,
                "batchNumber", jdbc.queryForObject("SELECT batch_number FROM t_stock_batch WHERE id = ?::uuid", String.class, batch),
                "expiryDate", LocalDate.now(ZONE).plusDays(60).toString(), "quantity", 5));
        post(200, "/api/v1/stock/batches/" + batch + "/adjust", clinic.pharmacist(), Map.of("quantity", -4, "reason", "Broken"));
        post(200, "/api/v1/stock/batches/" + batch + "/adjust", clinic.pharmacist(), Map.of("quantity", 2, "reason", "Recount"));
        post(200, dispensePath(encounterWithPrescription(clinic, List.of(item(medicine, 6)))), clinic.pharmacist(), null);

        assertEquals(17, onHand(batch));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM t_stock_batch WHERE facility_id = ?::uuid", Integer.class, clinic.facilityId()));
        assertEquals(0, jdbc.queryForObject("""
                SELECT count(*) FROM t_stock_batch b
                WHERE b.quantity_on_hand <> (SELECT coalesce(sum(m.quantity), 0) FROM t_stock_movement m WHERE m.batch_id = b.id)""", Integer.class));
    }

    @Test
    void stockCannotGoNegativeAndMovementsCannotBeChanged() throws Exception {
        Clinic clinic = newClinic(5);
        String medicine = medicine(clinic);
        String batch = receive(clinic, medicine, 60, 5);

        post(409, "/api/v1/stock/batches/" + batch + "/adjust", clinic.pharmacist(), Map.of("quantity", -6, "reason", "Too many"));
        post(400, "/api/v1/stock/batches/" + batch + "/adjust", clinic.pharmacist(), Map.of("quantity", 0, "reason", "Nothing"));
        post(400, "/api/v1/stock/batches/" + batch + "/adjust", clinic.pharmacist(), Map.of("quantity", -1, "reason", ""));
        post(403, "/api/v1/stock/batches/" + batch + "/adjust", clinic.doctor(), Map.of("quantity", -1, "reason", "No"));
        assertEquals(5, onHand(batch));

        assertThrows(Exception.class, () -> jdbc.update("UPDATE t_stock_batch SET quantity_on_hand = -1 WHERE id = ?::uuid", batch));
        assertThrows(Exception.class, () -> jdbc.update("UPDATE t_stock_movement SET quantity = 99 WHERE batch_id = ?::uuid", batch));
        assertThrows(Exception.class, () -> jdbc.update("DELETE FROM t_stock_movement WHERE batch_id = ?::uuid", batch));
    }

    @Test
    void receivingStockValidatesTheExpiryDateAndTopsUpExistingBatches() throws Exception {
        Clinic clinic = newClinic(5);
        String medicine = medicine(clinic);
        Map<String, Object> past = Map.of("medicineId", medicine, "batchNumber", "P-1",
                "expiryDate", LocalDate.now(ZONE).minusDays(1).toString(), "quantity", 5);
        post(400, "/api/v1/stock/receive", clinic.pharmacist(), past);

        Map<String, Object> first = Map.of("medicineId", medicine, "batchNumber", "T-1",
                "expiryDate", LocalDate.now(ZONE).plusDays(30).toString(), "quantity", 5);
        String batch = post(201, "/api/v1/stock/receive", clinic.pharmacist(), first).path("id").asString();
        assertEquals(batch, post(201, "/api/v1/stock/receive", clinic.pharmacist(), first).path("id").asString());
        post(409, "/api/v1/stock/receive", clinic.pharmacist(), Map.of("medicineId", medicine, "batchNumber", "T-1",
                "expiryDate", LocalDate.now(ZONE).plusDays(31).toString(), "quantity", 5));

        assertEquals(10, onHand(batch));
        assertEquals(2, movements(batch, "RECEIVE"));
    }

    @Test
    void prescribingAnAllergenIsRefusedUnlessTheDoctorGivesAReason() throws Exception {
        Clinic clinic = newClinic(5);
        ensureIcd10();
        String medicine = medicine(clinic);
        receive(clinic, medicine, 60, 10);
        String encounterId = encounterInConsultation(clinic);
        String patientId = get(200, "/api/v1/encounters/" + encounterId, clinic.doctor()).path("patientId").asString();
        post(201, "/api/v1/patients/" + patientId + "/allergies", clinic.nurse(), Map.of("medicineId", medicine, "note", "Anaphylaxis"));
        String prescription = "/api/v1/encounters/" + encounterId + "/prescription";

        JsonNode conflicts = put(409, prescription, clinic.doctor(), Map.of("items", List.of(item(medicine, 2))));
        assertEquals(1, conflicts.size());
        assertEquals(medicine, conflicts.path(0).path("medicineId").asString());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM t_prescription WHERE encounter_id = ?::uuid", Integer.class, encounterId));

        JsonNode saved = put(200, prescription, clinic.doctor(), Map.of("items", List.of(Map.of("medicineId", medicine,
                "quantity", 2, "instructions", "3x1", "allergyOverrideReason", "Desensitised, specialist advice"))));
        assertEquals("Desensitised, specialist advice", saved.path("items").path(0).path("allergyOverrideReason").asString());
        assertEquals("Desensitised, specialist advice", jdbc.queryForObject(
                "SELECT allergy_override_reason FROM t_prescription_item i JOIN t_prescription p ON p.id = i.prescription_id WHERE p.encounter_id = ?::uuid",
                String.class, encounterId));
    }

    @Test
    void thePrescriptionIsLockedOnceTheNoteIsSignedAndOnlyItsDoctorWritesIt() throws Exception {
        Clinic clinic = newClinic(5);
        ensureIcd10();
        String medicine = medicine(clinic);
        receive(clinic, medicine, 60, 10);
        String registered = newEncounter(clinic);
        put(409, "/api/v1/encounters/" + registered + "/prescription", clinic.doctor(), Map.of("items", List.of(item(medicine, 1))));

        String encounterId = encounterWithPrescription(clinic, List.of(item(medicine, 2)));

        put(409, "/api/v1/encounters/" + encounterId + "/prescription", clinic.doctor(), Map.of("items", List.of(item(medicine, 5))));
        put(403, "/api/v1/encounters/" + encounterId + "/prescription", clinic.nurse(), Map.of("items", List.of(item(medicine, 5))));
        assertEquals(2, get(200, "/api/v1/encounters/" + encounterId + "/prescription", clinic.pharmacist()).path("items").path(0).path("quantity").asInt());
    }

    @Test
    void aMedicineWithoutAPriceAtTheFacilityCannotBePrescribed() throws Exception {
        Clinic clinicA = newClinic(5);
        Clinic clinicB = newClinic(5);
        String medicine = medicine(clinicA);
        ensureIcd10();
        String encounterId = encounterInConsultation(clinicB);

        put(409, "/api/v1/encounters/" + encounterId + "/prescription", clinicB.doctor(), Map.of("items", List.of(item(medicine, 1))));
    }

    @Test
    void anotherFacilityCannotSeeAdjustOrDispenseStock() throws Exception {
        Clinic clinicA = newClinic(5);
        Clinic clinicB = newClinic(5);
        String medicine = medicine(clinicA);
        String batch = receive(clinicA, medicine, 60, 10);
        String encounterId = encounterWithPrescription(clinicA, List.of(item(medicine, 4)));

        assertEquals(0, get(200, "/api/v1/stock/batches", clinicB.pharmacist()).size());
        get(404, "/api/v1/stock/batches/" + batch + "/movements", clinicB.pharmacist());
        post(404, "/api/v1/stock/batches/" + batch + "/adjust", clinicB.pharmacist(), Map.of("quantity", -1, "reason", "Steal"));
        post(404, dispensePath(encounterId), clinicB.pharmacist(), null);
        assertEquals(10, onHand(batch));
        assertEquals("PHARMACY", stateOf(clinicA, encounterId));
    }
}
