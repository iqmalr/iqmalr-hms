package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.entity.Triage;
import org.iqmalr.hms.model.request.TriageRequest;
import org.iqmalr.hms.model.response.EmergencyVisit;
import org.iqmalr.hms.service.TriageService;
import org.iqmalr.hms.model.request.EmergencyRequest;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.service.EncounterService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Emergency")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class EmergencyController {
    private static final String CLINICAL = "hasAnyRole('NURSE', 'DOCTOR')";

    private final EncounterService encounterService;
    private final TriageService triageService;

    @PostMapping("/emergency-encounters")
    @PreAuthorize("hasAnyRole('REGISTRATION', 'NURSE')")
    public ResponseEntity<CommonResponse<Encounter>> register(@Valid @RequestBody EmergencyRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Emergency encounter registered", encounterService.registerEmergency(request));
    }

    @GetMapping("/emergency-encounters")
    @PreAuthorize("hasAnyRole('REGISTRATION', 'NURSE', 'DOCTOR', 'ADMIN')")
    public ResponseEntity<CommonResponse<List<EmergencyVisit>>> openVisits() {
        return CommonResponse.of(HttpStatus.OK, "OK", triageService.openVisits());
    }

    @PostMapping("/encounters/{encounterId}/triage")
    @PreAuthorize(CLINICAL)
    public ResponseEntity<CommonResponse<Triage>> triage(@PathVariable UUID encounterId, @Valid @RequestBody TriageRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Triage recorded", triageService.record(encounterId, request));
    }

    @GetMapping("/encounters/{encounterId}/triage")
    @PreAuthorize(CLINICAL)
    public ResponseEntity<CommonResponse<List<Triage>>> history(@PathVariable UUID encounterId) {
        return CommonResponse.of(HttpStatus.OK, "OK", triageService.history(encounterId));
    }
}
