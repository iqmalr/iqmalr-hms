package org.iqmalr.hms.controller;

import org.iqmalr.hms.service.PrescriptionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.model.request.PrescriptionRequest;
import org.iqmalr.hms.model.response.PrescriptionResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Prescriptions")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/encounters/{encounterId}/prescription")
public class PrescriptionController {
    private final PrescriptionService prescriptionService;

    @PutMapping
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<CommonResponse<PrescriptionResponse>> save(@PathVariable UUID encounterId, @Valid @RequestBody PrescriptionRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Prescription saved", prescriptionService.save(encounterId, request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('DOCTOR', 'NURSE', 'PHARMACIST')")
    public ResponseEntity<CommonResponse<PrescriptionResponse>> get(@PathVariable UUID encounterId) {
        return CommonResponse.of(HttpStatus.OK, "OK", prescriptionService.get(encounterId));
    }

    @PostMapping("/dispense")
    @PreAuthorize("hasRole('PHARMACIST')")
    public ResponseEntity<CommonResponse<PrescriptionResponse>> dispense(@PathVariable UUID encounterId,
                                                                   @RequestParam(required = false) UUID depotId) {
        return CommonResponse.of(HttpStatus.OK, "Prescription dispensed", prescriptionService.dispense(encounterId, depotId));
    }
}
