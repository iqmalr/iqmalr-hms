package org.iqmalr.hms.service;

import org.iqmalr.hms.model.response.DailySummary;
import org.iqmalr.hms.model.response.InvoiceResponse;
import org.iqmalr.hms.model.request.PaymentRequest;
import org.iqmalr.hms.event.EncounterStatusChanged;
import java.time.LocalDate;
import java.util.UUID;

public interface BillingService {
    void onEncounterStatusChanged(EncounterStatusChanged event);

    InvoiceResponse pay(UUID invoiceId, PaymentRequest request);

    InvoiceResponse voidPayment(UUID paymentId, String reason);

    InvoiceResponse get(UUID invoiceId);

    InvoiceResponse getByEncounter(UUID encounterId);

    DailySummary dailySummary(LocalDate date);
}
