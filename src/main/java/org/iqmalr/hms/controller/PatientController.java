package org.iqmalr.hms.controller;

import org.iqmalr.hms.entity.PatientAllergy;
import org.iqmalr.hms.service.PatientService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.model.request.AllergyRequest;
import org.iqmalr.hms.model.request.MergeRequest;
import org.iqmalr.hms.model.request.PatientRequest;
import org.iqmalr.hms.model.response.PatientResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@Tag(name = "Patients")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/patients")
public class PatientController {
    private static final String CAN_WRITE = "hasAnyRole('ADMIN', 'REGISTRATION')";
    private static final String CAN_READ = "hasAnyRole('ADMIN', 'REGISTRATION', 'NURSE', 'DOCTOR', 'PHARMACIST')";
    private static final String CAN_RECORD_ALLERGY = "hasAnyRole('NURSE', 'DOCTOR')";

    private final PatientService patientService;

    @PostMapping
    @PreAuthorize(CAN_WRITE)
    public ResponseEntity<CommonResponse<PatientResponse>> register(@Valid @RequestBody PatientRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Patient registered", patientService.register(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize(CAN_WRITE)
    public ResponseEntity<CommonResponse<PatientResponse>> update(@PathVariable UUID id, @Valid @RequestBody PatientRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Patient updated", patientService.update(id, request));
    }

    @PostMapping("/{id}/merge")
    @PreAuthorize(CAN_WRITE)
    public ResponseEntity<CommonResponse<PatientResponse>> merge(@PathVariable UUID id, @Valid @RequestBody MergeRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Patient merged", patientService.merge(id, request.targetPatientId()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(CAN_WRITE)
    public ResponseEntity<CommonResponse<Void>> delete(@PathVariable UUID id) {
        patientService.delete(id);
        return CommonResponse.of(HttpStatus.OK, "Patient deleted", null);
    }

    @GetMapping("/{id}")
    @PreAuthorize(CAN_READ)
    public ResponseEntity<CommonResponse<PatientResponse>> get(@PathVariable UUID id) {
        return CommonResponse.of(HttpStatus.OK, "OK", patientService.get(id));
    }

    @GetMapping
    @PreAuthorize(CAN_READ)
    public ResponseEntity<CommonResponse<Page<PatientResponse>>> search(
            @RequestParam(required = false) String mrn,
            @RequestParam(required = false) String nik,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate birthDate,
            Pageable pageable) {
        return CommonResponse.of(HttpStatus.OK, "OK", patientService.search(mrn, nik, name, birthDate, pageable));
    }

    @PostMapping("/{id}/allergies")
    @PreAuthorize(CAN_RECORD_ALLERGY)
    public ResponseEntity<CommonResponse<PatientAllergy>> addAllergy(@PathVariable UUID id, @Valid @RequestBody AllergyRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Allergy recorded", patientService.addAllergy(id, request));
    }

    @DeleteMapping("/{id}/allergies/{allergyId}")
    @PreAuthorize(CAN_RECORD_ALLERGY)
    public ResponseEntity<CommonResponse<Void>> removeAllergy(@PathVariable UUID id, @PathVariable UUID allergyId) {
        patientService.removeAllergy(id, allergyId);
        return CommonResponse.of(HttpStatus.OK, "Allergy removed", null);
    }
}
