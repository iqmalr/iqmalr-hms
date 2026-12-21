package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConcurrentPaymentTest extends ConcurrencyTestSupport {
    @Test
    void parallelPaymentsNeverExceedTheInvoiceTotal() throws Exception {
        Clinic clinic = newClinic(5);
        String medicine = stockedMedicine(clinic, 2000, 20);
        String encounterId = encounterInPharmacy(clinic, medicine, 5);
        post(200, "/api/v1/encounters/" + encounterId + "/prescription/dispense", clinic.pharmacist(), null);
        JsonNode invoice = get(200, "/api/v1/encounters/" + encounterId + "/invoice", clinic.cashier()).path("invoice");
        String invoiceId = invoice.path("id").asString();
        long total = invoice.path("totalAmount").asLong();
        assertEquals(20000, total);
        String path = "/api/v1/invoices/" + invoiceId + "/payments";
        List<Callable<Integer>> payments = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            payments.add(() -> statusOf(HttpMethod.POST, path, clinic.cashier(), Map.of("amount", 5000, "method", "CASH")));
        }

        List<Integer> statuses = inParallel(payments);

        assertEquals(4, count(statuses, 201), statuses.toString());
        assertEquals(3, count(statuses, 409), statuses.toString());
        assertEquals(total, jdbc.queryForObject(
                "SELECT sum(amount) FROM t_payment WHERE invoice_id = ?::uuid AND voided_at IS NULL", Long.class, invoiceId));
        assertEquals("PAID", jdbc.queryForObject("SELECT status FROM t_invoice WHERE id = ?::uuid", String.class, invoiceId));
        assertEquals("COMPLETED", jdbc.queryForObject("SELECT status FROM t_encounter WHERE id = ?::uuid", String.class, encounterId));
    }

    @Test
    void oversizedParallelPaymentsLeaveTheInvoiceUnderpaidNotOverpaid() throws Exception {
        Clinic clinic = newClinic(5);
        String medicine = stockedMedicine(clinic, 2000, 20);
        String encounterId = encounterInPharmacy(clinic, medicine, 5);
        post(200, "/api/v1/encounters/" + encounterId + "/prescription/dispense", clinic.pharmacist(), null);
        String invoiceId = get(200, "/api/v1/encounters/" + encounterId + "/invoice", clinic.cashier()).path("invoice").path("id").asString();
        String path = "/api/v1/invoices/" + invoiceId + "/payments";
        List<Callable<Integer>> payments = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            payments.add(() -> statusOf(HttpMethod.POST, path, clinic.cashier(), Map.of("amount", 7000, "method", "QRIS")));
        }

        List<Integer> statuses = inParallel(payments);

        assertEquals(2, count(statuses, 201), statuses.toString());
        assertEquals(2, count(statuses, 409), statuses.toString());
        assertEquals(14000, jdbc.queryForObject(
                "SELECT sum(amount) FROM t_payment WHERE invoice_id = ?::uuid AND voided_at IS NULL", Long.class, invoiceId));
        assertEquals("PARTIALLY_PAID", jdbc.queryForObject("SELECT status FROM t_invoice WHERE id = ?::uuid", String.class, invoiceId));
    }
}
