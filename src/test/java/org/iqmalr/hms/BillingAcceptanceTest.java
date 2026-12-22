package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BillingAcceptanceTest extends ConcurrencyTestSupport {
    String invoiceId(Clinic clinic, String encounterId) throws Exception {
        return invoiceOf(clinic, encounterId).path("invoice").path("id").asString();
    }

    JsonNode pay(Clinic clinic, String invoiceId, long amount, String method) throws Exception {
        return post(201, "/api/v1/invoices/" + invoiceId + "/payments", clinic.cashier(), Map.of("amount", amount, "method", method));
    }

    long lines(JsonNode invoice, String type) {
        long count = 0;
        for (JsonNode item : invoice.path("items")) {
            if (type.equals(item.path("type").asString())) {
                count++;
            }
        }
        return count;
    }

    String service(Clinic clinic, String name, long price) throws Exception {
        return post(201, "/api/v1/services", clinic.admin(), Map.of("name", name, "category", "PROCEDURE", "price", price)).path("id").asString();
    }

    String medicine(Clinic clinic, long price, int stock) throws Exception {
        String id = post(201, "/api/v1/medicines", clinic.pharmacist(),
                Map.of("name", "Medicine " + SEQUENCE.incrementAndGet(), "unit", "tablet")).path("id").asString();
        put(200, "/api/v1/medicines/" + id + "/price", clinic.pharmacist(), Map.of("price", price));
        post(201, "/api/v1/stock/receive", clinic.pharmacist(), Map.of("medicineId", id, "batchNumber", "B-" + SEQUENCE.incrementAndGet(),
                "expiryDate", LocalDate.now(ZONE).plusDays(60).toString(), "quantity", stock));
        return id;
    }

    String billedEncounterWithTwoProceduresAndThreeMedicines(Clinic clinic, String washing, String suturing, List<String> medicines) throws Exception {
        ensureIcd10();
        String encounterId = encounterInConsultation(clinic);
        String base = "/api/v1/encounters/" + encounterId;
        put(200, base + "/note", clinic.doctor(), Map.of("subjective", "Cut", "assessment", "Wound",
                "diagnoses", List.of(Map.of("icd10Code", "J06.9", "primary", true)),
                "procedures", List.of(Map.of("serviceId", washing, "quantity", 1), Map.of("serviceId", suturing, "quantity", 2))));
        put(200, base + "/prescription", clinic.doctor(), Map.of("items", List.of(
                Map.of("medicineId", medicines.get(0), "quantity", 2), Map.of("medicineId", medicines.get(1), "quantity", 1),
                Map.of("medicineId", medicines.get(2), "quantity", 3))));
        post(200, base + "/note/sign", clinic.doctor(), null);
        post(200, base + "/prescription/dispense", clinic.pharmacist(), null);
        assertEquals("BILLING", stateOf(clinic, encounterId));
        return encounterId;
    }

    @Test
    void theInvoiceHasOneLinePerFeeProcedureAndDispensedMedicineAtTheirPriceOfTheMoment() throws Exception {
        Clinic clinic = newClinic(5);
        String washing = service(clinic, "Washing", 20000);
        String suturing = service(clinic, "Suturing", 35000);
        List<String> medicines = List.of(medicine(clinic, 1000, 10), medicine(clinic, 2000, 10), medicine(clinic, 3000, 10));
        String encounterId = billedEncounterWithTwoProceduresAndThreeMedicines(clinic, washing, suturing, medicines);

        JsonNode invoice = invoiceOf(clinic, encounterId);

        assertEquals(6, invoice.path("items").size());
        assertEquals(1, lines(invoice, "REGISTRATION"));
        assertEquals(2, lines(invoice, "SERVICE"));
        assertEquals(3, lines(invoice, "MEDICINE"));
        long expected = 10000 + 20000 + 2 * 35000 + 2 * 1000 + 2000 + 3 * 3000;
        assertEquals(expected, invoice.path("invoice").path("totalAmount").asLong());
        assertEquals("INV-", invoice.path("invoice").path("invoiceNumber").asString().substring(0, 4));

        put(200, "/api/v1/services/" + washing, clinic.admin(), Map.of("name", "Washing", "category", "PROCEDURE", "price", 99999));
        put(200, "/api/v1/medicines/" + medicines.get(0) + "/price", clinic.pharmacist(), Map.of("price", 77777));
        JsonNode again = invoiceOf(clinic, encounterId);
        assertEquals(expected, again.path("invoice").path("totalAmount").asLong());
        assertEquals(6, again.path("items").size());
    }

    @Test
    void anEncounterWithoutAPrescriptionHasNoMedicineLines() throws Exception {
        Clinic clinic = newClinic(5);

        JsonNode invoice = invoiceOf(clinic, encounterInBilling(clinic));

        assertEquals(0, lines(invoice, "MEDICINE"));
        assertEquals(10000, invoice.path("invoice").path("totalAmount").asLong());
        assertEquals("UNPAID", invoice.path("invoice").path("status").asString());
    }

    @Test
    void twoPartialPaymentsThatSumToTheTotalCompleteTheEncounter() throws Exception {
        Clinic clinic = newClinic(5);
        String encounterId = encounterInBilling(clinic);
        String invoiceId = invoiceId(clinic, encounterId);

        assertEquals("PARTIALLY_PAID", pay(clinic, invoiceId, 4000, "CASH").path("invoice").path("status").asString());
        assertEquals("BILLING", stateOf(clinic, encounterId));
        post(409, "/api/v1/invoices/" + invoiceId + "/payments", clinic.cashier(), Map.of("amount", 6001, "method", "CASH"));
        post(400, "/api/v1/invoices/" + invoiceId + "/payments", clinic.cashier(), Map.of("amount", 0, "method", "CASH"));
        post(400, "/api/v1/invoices/" + invoiceId + "/payments", clinic.cashier(), Map.of("amount", 100, "method", "BARTER"));

        JsonNode paid = pay(clinic, invoiceId, 6000, "TRANSFER");
        assertEquals("PAID", paid.path("invoice").path("status").asString());
        assertEquals(10000, paid.path("invoice").path("paidAmount").asLong());
        assertEquals("COMPLETED", stateOf(clinic, encounterId));
        post(409, "/api/v1/invoices/" + invoiceId + "/payments", clinic.cashier(), Map.of("amount", 1, "method", "CASH"));
    }

    @Test
    void aVoidNeedsAReasonAndKeepsThePaymentOnRecordWithoutCountingIt() throws Exception {
        Clinic clinic = newClinic(5);
        String invoiceId = invoiceId(clinic, encounterInBilling(clinic));
        String paymentId = pay(clinic, invoiceId, 4000, "CASH").path("payments").path(0).path("id").asString();

        post(400, "/api/v1/payments/" + paymentId + "/void", clinic.cashier(), Map.of("reason", ""));
        post(400, "/api/v1/payments/" + paymentId + "/void", clinic.cashier(), Map.of());
        post(403, "/api/v1/payments/" + paymentId + "/void", clinic.doctor(), Map.of("reason", "No"));
        JsonNode voided = post(200, "/api/v1/payments/" + paymentId + "/void", clinic.admin(), Map.of("reason", "Wrong amount"));
        post(409, "/api/v1/payments/" + paymentId + "/void", clinic.cashier(), Map.of("reason", "Again"));

        assertEquals(0, voided.path("invoice").path("paidAmount").asLong());
        assertEquals("UNPAID", voided.path("invoice").path("status").asString());
        JsonNode stored = get(200, "/api/v1/invoices/" + invoiceId, clinic.cashier()).path("payments");
        assertEquals(1, stored.size());
        assertEquals("Wrong amount", stored.path(0).path("voidReason").asString());
        assertEquals(4000, stored.path(0).path("amount").asLong());
        assertEquals(10000, pay(clinic, invoiceId, 10000, "CARD").path("invoice").path("paidAmount").asLong());
    }

    @Test
    void voidingOnAPaidInvoiceReopensItAndTheEncounterStaysCompleted() throws Exception {
        Clinic clinic = newClinic(5);
        String encounterId = encounterInBilling(clinic);
        String invoiceId = invoiceId(clinic, encounterId);
        String paymentId = pay(clinic, invoiceId, 10000, "CASH").path("payments").path(0).path("id").asString();
        assertEquals("COMPLETED", stateOf(clinic, encounterId));

        JsonNode reopened = post(200, "/api/v1/payments/" + paymentId + "/void", clinic.cashier(), Map.of("reason", "Mistake"));

        assertEquals("UNPAID", reopened.path("invoice").path("status").asString());
        assertEquals("COMPLETED", stateOf(clinic, encounterId));
        assertEquals("PAID", pay(clinic, invoiceId, 10000, "QRIS").path("invoice").path("status").asString());
        assertEquals("COMPLETED", stateOf(clinic, encounterId));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM t_outbox_event WHERE aggregate_id = ?::uuid", Integer.class, encounterId));
    }

    @Test
    void paymentsAndInvoiceLinesCanNeverBeEditedOrDeleted() throws Exception {
        Clinic clinic = newClinic(5);
        String invoiceId = invoiceId(clinic, encounterInBilling(clinic));
        String paymentId = pay(clinic, invoiceId, 3000, "CASH").path("payments").path(0).path("id").asString();
        String itemId = get(200, "/api/v1/invoices/" + invoiceId, clinic.cashier()).path("items").path(0).path("id").asString();

        for (HttpMethod method : List.of(HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE)) {
            for (String path : List.of("/api/v1/payments/" + paymentId, "/api/v1/invoices/" + invoiceId,
                    "/api/v1/invoices/" + invoiceId + "/items/" + itemId, "/api/v1/invoices/" + invoiceId + "/payments/" + paymentId)) {
                int status = statusOf(method, path, clinic.cashier(), Map.of("amount", 1));
                assertTrue(status == 404 || status == 405, method + " " + path + " -> " + status);
            }
        }
        assertThrows(Exception.class, () -> jdbc.update("UPDATE t_payment SET amount = 1 WHERE id = ?::uuid", paymentId));
        assertThrows(Exception.class, () -> jdbc.update("DELETE FROM t_payment WHERE id = ?::uuid", paymentId));
        assertThrows(Exception.class, () -> jdbc.update("UPDATE t_invoice_item SET unit_price = 1 WHERE id = ?::uuid", itemId));
        assertThrows(Exception.class, () -> jdbc.update("DELETE FROM t_invoice_item WHERE id = ?::uuid", itemId));
    }

    @Test
    void theDailySummaryEqualsTheDaysNonVoidedPayments() throws Exception {
        Clinic clinic = newClinic(5);
        String first = invoiceId(clinic, encounterInBilling(clinic));
        String second = invoiceId(clinic, encounterInBilling(clinic));
        pay(clinic, first, 3000, "CASH");
        pay(clinic, first, 2000, "QRIS");
        String wrong = pay(clinic, second, 7000, "CASH").path("payments").path(0).path("id").asString();
        pay(clinic, second, 1000, "CARD");
        post(200, "/api/v1/payments/" + wrong + "/void", clinic.cashier(), Map.of("reason", "Typo"));

        JsonNode summary = get(200, "/api/v1/reports/cashier-daily", clinic.cashier());

        assertEquals(6000, summary.path("total").asLong());
        assertEquals(3000, summary.path("totalByMethod").path("CASH").asLong());
        assertEquals(2000, summary.path("totalByMethod").path("QRIS").asLong());
        assertEquals(1000, summary.path("totalByMethod").path("CARD").asLong());
        assertEquals(1, summary.path("voided").size());
        assertEquals(7000, summary.path("voided").path(0).path("amount").asLong());
        assertEquals(jdbc.queryForObject("SELECT sum(amount) FROM t_payment WHERE facility_id = ?::uuid AND voided_at IS NULL", Long.class,
                clinic.facilityId()), summary.path("total").asLong());
    }

    @Test
    void invoiceNumbersAreConsecutiveWhenEncountersReachBillingTogether() throws Exception {
        Clinic clinic = newClinic(20);
        ensureIcd10();
        int encounters = 8;
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < encounters; i++) {
            String encounterId = encounterInConsultation(clinic);
            put(200, "/api/v1/encounters/" + encounterId + "/note", clinic.doctor(), noteBody());
            ids.add(encounterId);
        }
        List<Callable<Integer>> signings = new ArrayList<>();
        for (String id : ids) {
            signings.add(() -> statusOf(HttpMethod.POST, "/api/v1/encounters/" + id + "/note/sign", clinic.doctor(), null));
        }

        List<Integer> statuses = inParallel(signings);

        assertEquals(encounters, count(statuses, 200), statuses.toString());
        List<String> numbers = jdbc.queryForList(
                "SELECT invoice_number FROM t_invoice WHERE facility_id = ?::uuid ORDER BY invoice_number", String.class, clinic.facilityId());
        assertEquals(IntStream.rangeClosed(1, encounters).mapToObj("INV-%08d"::formatted).toList(), numbers);
    }

    @Test
    void onlyTheCashierPaysAndAnotherFacilityCannotTouchTheInvoice() throws Exception {
        Clinic clinicA = newClinic(5);
        Clinic clinicB = newClinic(5);
        String encounterId = encounterInBilling(clinicA);
        String invoiceId = invoiceId(clinicA, encounterId);
        String paymentId = pay(clinicA, invoiceId, 2000, "CASH").path("payments").path(0).path("id").asString();
        Map<String, Object> payment = Map.of("amount", 1000, "method", "CASH");

        for (String token : List.of(clinicA.admin(), clinicA.registration(), clinicA.doctor())) {
            post(403, "/api/v1/invoices/" + invoiceId + "/payments", token, payment);
        }
        get(403, "/api/v1/invoices/" + invoiceId, clinicA.doctor());
        get(404, "/api/v1/invoices/" + invoiceId, clinicB.cashier());
        get(404, "/api/v1/encounters/" + encounterId + "/invoice", clinicB.cashier());
        post(404, "/api/v1/invoices/" + invoiceId + "/payments", clinicB.cashier(), payment);
        post(404, "/api/v1/payments/" + paymentId + "/void", clinicB.cashier(), Map.of("reason", "Steal"));
        assertEquals(0, get(200, "/api/v1/reports/cashier-daily", clinicB.cashier()).path("total").asLong());
        assertEquals(2000, get(200, "/api/v1/invoices/" + invoiceId, clinicA.cashier()).path("invoice").path("paidAmount").asLong());
    }
}
