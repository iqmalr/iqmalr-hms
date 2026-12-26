package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.entity.Referral;
import org.iqmalr.hms.model.request.ReferralRequest;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.service.ReferralService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Referrals")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/encounters/{encounterId}/referrals")
public class ReferralController {
    private final ReferralService referrals;

    @PostMapping
    @PreAuthorize("hasAnyRole('REGISTRATION', 'DOCTOR')")
    public ResponseEntity<CommonResponse<Referral>> record(@PathVariable UUID encounterId, @Valid @RequestBody ReferralRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Referral recorded", referrals.record(encounterId, request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('REGISTRATION', 'NURSE', 'DOCTOR')")
    public ResponseEntity<CommonResponse<List<Referral>>> history(@PathVariable UUID encounterId) {
        return CommonResponse.of(HttpStatus.OK, "OK", referrals.history(encounterId));
    }
}
