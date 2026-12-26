package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.entity.MedicationAdministration;
import org.iqmalr.hms.entity.MedicationOrder;
import org.iqmalr.hms.model.request.CancelRequest;
import org.iqmalr.hms.model.request.MedicationOrderRequest;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.model.response.MedicationOrderResponse;
import org.iqmalr.hms.service.MedicationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Inpatient medication")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class MedicationController {
    private static final String DOCTOR = "hasRole('DOCTOR')";

    private final MedicationService medication;

    @PostMapping("/encounters/{encounterId}/medication-orders")
    @PreAuthorize(DOCTOR)
    public ResponseEntity<CommonResponse<MedicationOrder>> order(@PathVariable UUID encounterId, @Valid @RequestBody MedicationOrderRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Medication ordered", medication.order(encounterId, request));
    }

    @GetMapping("/encounters/{encounterId}/medication-orders")
    @PreAuthorize("hasAnyRole('DOCTOR', 'NURSE', 'PHARMACIST')")
    public ResponseEntity<CommonResponse<List<MedicationOrderResponse>>> list(@PathVariable UUID encounterId) {
        return CommonResponse.of(HttpStatus.OK, "OK", medication.list(encounterId));
    }

    @PostMapping("/medication-orders/{id}/administrations")
    @PreAuthorize("hasAnyRole('NURSE', 'DOCTOR')")
    public ResponseEntity<CommonResponse<MedicationAdministration>> administer(@PathVariable UUID id,
                                                                     @RequestParam(required = false) UUID depotId) {
        return CommonResponse.of(HttpStatus.CREATED, "Dose recorded", medication.administer(id, depotId));
    }

    @PostMapping("/medication-orders/{id}/stop")
    @PreAuthorize(DOCTOR)
    public ResponseEntity<CommonResponse<MedicationOrder>> stop(@PathVariable UUID id, @Valid @RequestBody CancelRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Medication order stopped", medication.stop(id, request.reason()));
    }
}
