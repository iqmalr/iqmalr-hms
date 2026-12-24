package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InpatientBillingTest extends ConcurrencyTestSupport {
    @Test
    void dosesAndRoomDaysAreBilledAgainstTheDeposit() throws Exception {
        ensureIcd10();
        Clinic clinic = newClinic(5);
        String medicine = stockedMedicine(clinic, 1000, 5);
        String bed = newBed(clinic, 100000);
        String inpatient = admit(clinic, bed);
        String base = "/api/v1/encounters/" + inpatient;

        put(409, base + "/prescription", clinic.doctor(), Map.of("items", java.util.List.of(Map.of(
                "medicineId", medicine, "quantity", 1))));
        post(403, base + "/medication-orders", clinic.nurse(), Map.of("medicineId", medicine, "quantity", 2));
        String order = post(201, base + "/medication-orders", clinic.doctor(),
                Map.of("medicineId", medicine, "quantity", 2)).path("id").asString();
        String doses = "/api/v1/medication-orders/" + order + "/administrations";
        post(201, doses, clinic.nurse(), null);
        post(201, doses, clinic.nurse(), null);
        post(409, doses, clinic.nurse(), null);
        assertEquals(1, stockOf(medicine));
        assertEquals(2, get(200, base + "/medication-orders", clinic.nurse()).get(0).path("administrations").size());
        post(409, base + "/cancel", clinic.registration(), Map.of("reason", "x"));
        post(200, "/api/v1/medication-orders/" + order + "/stop", clinic.doctor(), Map.of("reason", "Recovered"));
        post(409, doses, clinic.nurse(), null);

        jdbc.update("UPDATE t_bed_assignment SET assigned_at = assigned_at - interval '2 days' WHERE encounter_id = ?::uuid", inpatient);
        post(201, base + "/deposits", clinic.cashier(), Map.of("amount", 300000, "method", "CASH"));
        JsonNode running = get(200, base + "/charges", clinic.cashier());
        assertEquals(10000 + 200000 + 4000, running.path("totalAmount").asInt());
        assertEquals(300000, running.path("depositAmount").asInt());

        put(200, base + "/note", clinic.doctor(), noteBody());
        post(200, base + "/note/sign", clinic.doctor(), null);
        post(200, "/api/v1/admissions/" + inpatient + "/discharge", clinic.doctor(), null);

        JsonNode invoice = invoiceOf(clinic, inpatient).path("invoice");
        assertEquals(214000, invoice.path("totalAmount").asInt());
        assertEquals(300000, invoice.path("paidAmount").asInt());
        assertEquals("BILLING", stateOf(clinic, inpatient));
        post(200, "/api/v1/invoices/" + invoice.path("id").asString() + "/settle", clinic.cashier(), Map.of("refundMethod", "CASH"));
        assertEquals(214000, invoiceOf(clinic, inpatient).path("invoice").path("paidAmount").asInt());
        assertEquals("COMPLETED", stateOf(clinic, inpatient));
    }

    @Test
    void aDepositBlocksCancellationUntilItIsVoided() throws Exception {
        Clinic clinic = newClinic(5);
        String inpatient = admit(clinic, newBed(clinic, 0));
        String base = "/api/v1/encounters/" + inpatient;
        String deposit = post(201, base + "/deposits", clinic.cashier(), Map.of("amount", 5000, "method", "CASH"))
                .path("id").asString();

        post(409, base + "/cancel", clinic.registration(), Map.of("reason", "x"));
        post(200, "/api/v1/payments/" + deposit + "/void", clinic.cashier(), Map.of("reason", "Cancelled"));
        post(200, base + "/cancel", clinic.registration(), Map.of("reason", "x"));
    }

    private int stockOf(String medicine) {
        return jdbc.queryForObject("SELECT sum(quantity_on_hand) FROM t_stock_batch WHERE medicine_id = ?::uuid",
                Integer.class, medicine);
    }

    private String admit(Clinic clinic, String bed) throws Exception {
        String practitioner = jdbc.queryForObject("SELECT practitioner_id::text FROM m_practice_schedule WHERE id = ?::uuid",
                String.class, clinic.scheduleId());
        return post(201, "/api/v1/admissions", clinic.registration(), Map.of("patientId", newPatient(clinic), "bedId", bed,
                "departmentId", clinic.departmentId(), "practitionerId", practitioner)).path("encounterId").asString();
    }

    private String newBed(Clinic clinic, int dailyRate) throws Exception {
        String ward = post(201, "/api/v1/wards", clinic.admin(), Map.of("name", "Ward " + SEQUENCE.incrementAndGet()))
                .path("id").asString();
        String room = post(201, "/api/v1/rooms", clinic.admin(),
                Map.of("wardId", ward, "name", "Room 1", "careClass", "CLASS_1", "dailyRate", dailyRate)).path("id").asString();
        return call(201, HttpMethod.POST, "/api/v1/beds", clinic.admin(), Map.of("roomId", room, "code", "A")).path("id").asString();
    }
}
