package org.iqmalr.hms.model.request;

import org.iqmalr.hms.entity.Invoice;
import org.iqmalr.hms.entity.InvoiceItem;
import org.iqmalr.hms.entity.Payment;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class BillingDto {
    private BillingDto() {
    }

    public record PaymentRequest(@Min(1) long amount, @NotNull Payment.Method method, @Size(max = 100) String reference) {
    }

    public record VoidRequest(@NotBlank @Size(max = 500) String reason) {
    }

    public record InvoiceResponse(Invoice invoice, List<InvoiceItem> items, List<Payment> payments) {
    }

    public record DailySummary(LocalDate date, Map<Payment.Method, Long> totalByMethod, long total, List<Payment> voided) {
    }
}
