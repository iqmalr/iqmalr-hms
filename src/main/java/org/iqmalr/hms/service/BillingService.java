package org.iqmalr.hms.service;

import org.iqmalr.hms.model.response.DailySummary;
import org.iqmalr.hms.model.response.InvoiceResponse;
import org.iqmalr.hms.model.request.PaymentRequest;
import org.iqmalr.hms.event.EncounterStatusChanged;
import java.time.LocalDate;
import org.iqmalr.hms.constant.PaymentMethod;
import org.iqmalr.hms.entity.Payment;
import org.iqmalr.hms.model.response.ChargesResponse;
import java.util.UUID;

public interface BillingService {
    void onEncounterStatusChanged(EncounterStatusChanged event);

    InvoiceResponse pay(UUID invoiceId, PaymentRequest request);

    InvoiceResponse voidPayment(UUID paymentId, String reason);

    Payment deposit(UUID encounterId, PaymentRequest request);

    ChargesResponse charges(UUID encounterId);

    InvoiceResponse settle(UUID invoiceId, PaymentMethod refundMethod);

    InvoiceResponse get(UUID invoiceId);

    InvoiceResponse getByEncounter(UUID encounterId);

    DailySummary dailySummary(LocalDate date);
}
