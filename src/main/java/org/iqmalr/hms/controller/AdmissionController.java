package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.entity.BedAssignment;
import org.iqmalr.hms.model.request.AdmissionRequest;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.service.AdmissionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Admissions")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admissions")
public class AdmissionController {
    private final AdmissionService admissions;

    @PostMapping
    @PreAuthorize("hasRole('REGISTRATION')")
    public ResponseEntity<CommonResponse<BedAssignment>> admit(@Valid @RequestBody AdmissionRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Patient admitted", admissions.admit(request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('REGISTRATION', 'NURSE', 'DOCTOR', 'ADMIN')")
    public ResponseEntity<CommonResponse<List<BedAssignment>>> listOccupied() {
        return CommonResponse.of(HttpStatus.OK, "OK", admissions.listOccupied());
    }
}
