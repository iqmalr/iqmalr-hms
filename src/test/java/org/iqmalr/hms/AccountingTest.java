package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AccountingTest extends ConcurrencyTestSupport {
    @Test
    void billingPaymentsAndReceiptsPostABalancedJournal() throws Exception {
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        String encounter = encounterInBilling(clinic);
        String invoice = invoiceOf(clinic, encounter).path("invoice").path("id").asString();
        String payments = "/api/v1/invoices/" + invoice + "/payments";
        String voided = post(201, payments, clinic.cashier(), Map.of("amount", 4000, "method", "CASH"))
                .path("payments").get(0).path("id").asString();
        post(200, "/api/v1/payments/" + voided + "/void", clinic.cashier(), Map.of("reason", "Wrong amount"));
        post(201, payments, clinic.cashier(), Map.of("amount", 10000, "method", "QRIS"));

        String supplier = post(201, "/api/v1/suppliers", clinic.pharmacist(), Map.of("name", "PT Farma")).path("id").asString();
        String medicine = post(201, "/api/v1/medicines", clinic.pharmacist(),
                Map.of("name", "Medicine " + SEQUENCE.incrementAndGet(), "unit", "tablet")).path("id").asString();
        String order = post(201, "/api/v1/purchase-orders", clinic.pharmacist(), Map.of("supplierId", supplier, "items",
                List.of(Map.of("medicineId", medicine, "quantity", 10, "unitPrice", 500)))).path("order").path("id").asString();
        post(201, "/api/v1/purchase-orders/" + order + "/receipts", clinic.pharmacist(), Map.of("medicineId", medicine,
                "batchNumber", "J-1", "expiryDate", LocalDate.now(ZONE).plusDays(90).toString(), "quantity", 4));

        String entries = "/api/v1/accounting/journal-entries";
        post(403, entries, clinic.cashier(), expense(100, 100));
        post(400, entries, clinic.admin(), expense(100, 90));
        post(201, entries, clinic.admin(), expense(300, 300));

        Map<String, Long> balances = balances(clinic);
        assertEquals(0, balances.get("RECEIVABLE"));
        assertEquals(-10000, balances.get("REVENUE"));
        assertEquals(10000, balances.get("BANK"));
        assertEquals(2000, balances.get("INVENTORY"));
        assertEquals(-2000, balances.get("PAYABLE"));
        assertEquals(-300, balances.get("CASH"));
        assertEquals(300, balances.get("EXPENSE"));
        assertEquals(6, get(200, entries, clinic.admin()).size());
        assertEquals(0, get(200, entries, other.admin()).size());
        assertEquals(Map.of(), balances(other));
        assertThrows(Exception.class, () -> jdbc.update("DELETE FROM t_journal_line"));
    }

    private Map<String, Long> balances(Clinic clinic) throws Exception {
        Map<String, Long> balances = new HashMap<>();
        for (JsonNode row : get(200, "/api/v1/accounting/trial-balance", clinic.admin())) {
            balances.put(row.path("account").asString(), row.path("debit").asLong() - row.path("credit").asLong());
        }
        return balances;
    }

    private static Map<String, Object> expense(long debit, long credit) {
        return Map.of("date", LocalDate.now(ZONE).toString(), "description", "Electricity", "lines", List.of(
                Map.of("account", "EXPENSE", "debit", debit, "credit", 0),
                Map.of("account", "CASH", "debit", 0, "credit", credit)));
    }
}
