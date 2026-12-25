package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.model.request.EmergencyRequest;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.service.EncounterService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Emergency")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/emergency-encounters")
public class EmergencyController {
    private final EncounterService encounterService;

    @PostMapping
    @PreAuthorize("hasAnyRole('REGISTRATION', 'NURSE')")
    public ResponseEntity<CommonResponse<Encounter>> register(@Valid @RequestBody EmergencyRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Emergency encounter registered", encounterService.registerEmergency(request));
    }
}
