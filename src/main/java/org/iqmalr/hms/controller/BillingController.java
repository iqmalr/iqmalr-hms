package org.iqmalr.hms.controller;

import org.iqmalr.hms.service.BillingService;
import org.iqmalr.hms.entity.Payment;
import org.iqmalr.hms.model.request.SettleRequest;
import org.iqmalr.hms.model.response.ChargesResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.DailySummary;
import org.iqmalr.hms.model.response.InvoiceResponse;
import org.iqmalr.hms.model.request.PaymentRequest;
import org.iqmalr.hms.model.request.VoidRequest;
import org.iqmalr.hms.model.response.CommonResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@Tag(name = "Billing")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class BillingController {
    private static final String CASHIER = "hasRole('CASHIER')";
    private static final String CASHIER_OR_ADMIN = "hasAnyRole('CASHIER', 'ADMIN')";

    private final BillingService billingService;

    @GetMapping("/invoices/{invoiceId}")
    @PreAuthorize(CASHIER_OR_ADMIN)
    public ResponseEntity<CommonResponse<InvoiceResponse>> get(@PathVariable UUID invoiceId) {
        return CommonResponse.of(HttpStatus.OK, "OK", billingService.get(invoiceId));
    }

    @GetMapping("/encounters/{encounterId}/invoice")
    @PreAuthorize(CASHIER_OR_ADMIN)
    public ResponseEntity<CommonResponse<InvoiceResponse>> getByEncounter(@PathVariable UUID encounterId) {
        return CommonResponse.of(HttpStatus.OK, "OK", billingService.getByEncounter(encounterId));
    }

    @PostMapping("/invoices/{invoiceId}/payments")
    @PreAuthorize(CASHIER)
    public ResponseEntity<CommonResponse<InvoiceResponse>> pay(@PathVariable UUID invoiceId, @Valid @RequestBody PaymentRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Payment recorded", billingService.pay(invoiceId, request));
    }

    @PostMapping("/payments/{paymentId}/void")
    @PreAuthorize(CASHIER_OR_ADMIN)
    public ResponseEntity<CommonResponse<InvoiceResponse>> voidPayment(@PathVariable UUID paymentId, @Valid @RequestBody VoidRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Payment voided", billingService.voidPayment(paymentId, request.reason()));
    }

    @PostMapping("/encounters/{encounterId}/deposits")
    @PreAuthorize(CASHIER)
    public ResponseEntity<CommonResponse<Payment>> deposit(@PathVariable UUID encounterId, @Valid @RequestBody PaymentRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Deposit recorded", billingService.deposit(encounterId, request));
    }

    @GetMapping("/encounters/{encounterId}/charges")
    @PreAuthorize(CASHIER_OR_ADMIN)
    public ResponseEntity<CommonResponse<ChargesResponse>> charges(@PathVariable UUID encounterId) {
        return CommonResponse.of(HttpStatus.OK, "OK", billingService.charges(encounterId));
    }

    @PostMapping("/invoices/{invoiceId}/settle")
    @PreAuthorize(CASHIER)
    public ResponseEntity<CommonResponse<InvoiceResponse>> settle(@PathVariable UUID invoiceId, @Valid @RequestBody SettleRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Invoice settled", billingService.settle(invoiceId, request.refundMethod()));
    }

    @GetMapping("/reports/cashier-daily")
    @PreAuthorize(CASHIER_OR_ADMIN)
    public ResponseEntity<CommonResponse<DailySummary>> dailySummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return CommonResponse.of(HttpStatus.OK, "OK", billingService.dailySummary(date));
    }
}
