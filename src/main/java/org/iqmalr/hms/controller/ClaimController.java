package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.ClaimData;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.service.ClaimService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Claims")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class ClaimController {
    private final ClaimService claims;

    @GetMapping("/encounters/{encounterId}/claim-data")
    @PreAuthorize("hasAnyRole('CASHIER', 'DOCTOR')")
    public ResponseEntity<CommonResponse<ClaimData>> claimData(@PathVariable UUID encounterId) {
        return CommonResponse.of(HttpStatus.OK, "OK", claims.claimData(encounterId));
    }
}
