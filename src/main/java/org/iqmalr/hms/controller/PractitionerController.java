package org.iqmalr.hms.controller;

import org.iqmalr.hms.service.PractitionerService;
import org.iqmalr.hms.model.request.PractitionerRequest;
import org.iqmalr.hms.entity.Practitioner;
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

@Tag(name = "Practitioners")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/practitioners")
public class PractitionerController {
    private final PractitionerService practitioners;

    @GetMapping
    public ResponseEntity<CommonResponse<List<Practitioner>>> list() {
        return CommonResponse.of(HttpStatus.OK, "OK", practitioners.list());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Practitioner>> create(@Valid @RequestBody PractitionerRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Practitioner created", practitioners.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Practitioner>> update(@PathVariable UUID id, @Valid @RequestBody PractitionerRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Practitioner updated", practitioners.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Void>> delete(@PathVariable UUID id) {
        practitioners.delete(id);
        return CommonResponse.of(HttpStatus.OK, "Practitioner deleted", null);
    }
}
