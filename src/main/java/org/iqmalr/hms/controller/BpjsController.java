package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.model.request.SepRequest;
import org.iqmalr.hms.model.response.BpjsEligibility;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.service.BpjsService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "BPJS")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('REGISTRATION')")
public class BpjsController {
    private final BpjsService bpjs;

    @GetMapping("/patients/{id}/bpjs-eligibility")
    public ResponseEntity<CommonResponse<BpjsEligibility>> eligibility(@PathVariable UUID id) {
        return CommonResponse.of(HttpStatus.OK, "OK", bpjs.eligibility(id));
    }

    @PostMapping("/encounters/{id}/sep")
    public ResponseEntity<CommonResponse<Encounter>> createSep(@PathVariable UUID id, @Valid @RequestBody SepRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "SEP created", bpjs.createSep(id, request.diagnosisCode()));
    }

    @DeleteMapping("/encounters/{id}/sep")
    public ResponseEntity<CommonResponse<Encounter>> deleteSep(@PathVariable UUID id) {
        return CommonResponse.of(HttpStatus.OK, "SEP deleted", bpjs.deleteSep(id));
    }
}
