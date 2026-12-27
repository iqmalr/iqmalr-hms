package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.request.JournalRequest;
import org.iqmalr.hms.model.response.AccountBalance;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.model.response.JournalEntryResponse;
import org.iqmalr.hms.service.AccountingService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "Accounting")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/accounting")
@PreAuthorize("hasRole('ADMIN')")
public class AccountingController {
    private final AccountingService accounting;

    @PostMapping("/journal-entries")
    public ResponseEntity<CommonResponse<JournalEntryResponse>> post(@Valid @RequestBody JournalRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Journal entry posted", accounting.post(request));
    }

    @GetMapping("/journal-entries")
    public ResponseEntity<CommonResponse<List<JournalEntryResponse>>> journal(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return CommonResponse.of(HttpStatus.OK, "OK", accounting.journal(from, to));
    }

    @GetMapping("/trial-balance")
    public ResponseEntity<CommonResponse<List<AccountBalance>>> trialBalance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return CommonResponse.of(HttpStatus.OK, "OK", accounting.trialBalance(from, to));
    }
}
