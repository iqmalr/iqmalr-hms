package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReportTest extends ConcurrencyTestSupport {
    private static final String VISITS = "/api/v1/reports/visits";
    private static final String OCCUPANCY = "/api/v1/reports/bed-occupancy";
    private static final String REVENUE = "/api/v1/reports/revenue";
    private static final String STOCK = "/api/v1/reports/stock";

    @Test
    void visitsAreCountedPerDepartmentAndStatusWithinTheFacility() throws Exception {
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        newEncounter(clinic);
        newEncounter(clinic);
        encounterInConsultation(clinic);

        Map<String, Long> totals = new HashMap<>();
        for (JsonNode row : get(200, VISITS, clinic.admin())) {
            assertEquals(clinic.departmentId(), row.path("departmentId").asString());
            assertEquals("AMB", row.path("type").asString());
            totals.put(row.path("status").asString(), row.path("total").asLong());
        }

        assertEquals(Map.of("REGISTERED", 2L, "IN_CONSULTATION", 1L), totals);
        assertEquals(0, get(200, VISITS, other.admin()).size());
        assertEquals(0, get(200, VISITS + "?to=" + LocalDate.now(ZONE).minusDays(1) + "&from="
                + LocalDate.now(ZONE).minusDays(7), clinic.admin()).size());
        get(403, VISITS, clinic.cashier());
    }

    @Test
    void occupancyCountsOccupiedBedsPerWard() throws Exception {
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        String ward = newWard(clinic, "A");
        newWard(clinic, "B");
        String room = post(201, "/api/v1/rooms", clinic.admin(), Map.of("wardId", ward, "name", "Room 1", "careClass", "CLASS_1"))
                .path("id").asString();
        String bed = post(201, "/api/v1/beds", clinic.admin(), Map.of("roomId", room, "code", "1")).path("id").asString();
        post(201, "/api/v1/beds", clinic.admin(), Map.of("roomId", room, "code", "2"));
        String practitioner = jdbc.queryForObject("SELECT practitioner_id::text FROM m_practice_schedule WHERE id = ?::uuid",
                String.class, clinic.scheduleId());
        post(201, "/api/v1/admissions", clinic.registration(), Map.of("patientId", newPatient(clinic), "bedId", bed,
                "departmentId", clinic.departmentId(), "practitionerId", practitioner));

        JsonNode rows = get(200, OCCUPANCY, clinic.admin());

        assertEquals(2, rows.size());
        assertEquals(2, rows.get(0).path("beds").asLong());
        assertEquals(1, rows.get(0).path("occupied").asLong());
        assertEquals(0, rows.get(1).path("beds").asLong());
        assertEquals(0, rows.get(1).path("occupied").asLong());
        assertEquals(0, get(200, OCCUPANCY, other.admin()).size());
        get(403, OCCUPANCY, clinic.cashier());
    }

    @Test
    void revenueSumsBilledItemsPerType() throws Exception {
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        encounterInBilling(clinic);
        encounterInBilling(clinic);

        JsonNode rows = get(200, REVENUE, clinic.admin());

        assertEquals(1, rows.size());
        assertEquals("REGISTRATION", rows.get(0).path("type").asString());
        assertEquals(2, rows.get(0).path("items").asLong());
        assertEquals(20000, rows.get(0).path("amount").asLong());
        assertEquals(0, get(200, REVENUE, other.admin()).size());
        assertEquals(0, get(200, REVENUE + "?from=" + LocalDate.now(ZONE).minusDays(7) + "&to="
                + LocalDate.now(ZONE).minusDays(1), clinic.admin()).size());
        get(403, REVENUE, clinic.cashier());
    }

    @Test
    void stockSumsBatchesPerMedicineAndSeparatesExpired() throws Exception {
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        String medicine = stockedMedicine(clinic, 1000, 10);
        post(201, "/api/v1/stock/receive", clinic.pharmacist(), Map.of("medicineId", medicine, "batchNumber", "OLD",
                "expiryDate", LocalDate.now(ZONE).plusDays(30).toString(), "quantity", 4));
        jdbc.update("UPDATE t_stock_batch SET expiry_date = ? WHERE medicine_id = ?::uuid AND batch_number = 'OLD'",
                LocalDate.now(ZONE).minusDays(1), medicine);

        JsonNode rows = get(200, STOCK, clinic.admin());

        assertEquals(1, rows.size());
        assertEquals(medicine, rows.get(0).path("medicineId").asString());
        assertEquals("tablet", rows.get(0).path("unit").asString());
        assertEquals(14, rows.get(0).path("onHand").asLong());
        assertEquals(4, rows.get(0).path("expired").asLong());
        assertEquals(0, get(200, STOCK, other.admin()).size());
        get(403, STOCK, clinic.cashier());
    }

    private String newWard(Clinic clinic, String name) throws Exception {
        return post(201, "/api/v1/wards", clinic.admin(), Map.of("name", name)).path("id").asString();
    }
}
