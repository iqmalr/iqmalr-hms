package org.iqmalr.hms.controller;

import org.iqmalr.hms.service.MedicalServiceService;
import org.iqmalr.hms.model.request.ServiceRequest;
import org.iqmalr.hms.entity.MedicalService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.CommonResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Services")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/services")
public class MedicalServiceController {
    private final MedicalServiceService services;

    @GetMapping
    public ResponseEntity<CommonResponse<List<MedicalService>>> list() {
        return CommonResponse.of(HttpStatus.OK, "OK", services.list());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<MedicalService>> create(@Valid @RequestBody ServiceRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Service created", services.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<MedicalService>> update(@PathVariable UUID id, @Valid @RequestBody ServiceRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Service updated", services.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Void>> delete(@PathVariable UUID id) {
        services.delete(id);
        return CommonResponse.of(HttpStatus.OK, "Service deleted", null);
    }
}
