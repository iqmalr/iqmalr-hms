package org.iqmalr.hms.controller;

import org.iqmalr.hms.service.FacilityService;
import org.iqmalr.hms.model.request.FacilityRequest;
import org.iqmalr.hms.entity.Facility;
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

@Tag(name = "Facilities")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/facilities")
@PreAuthorize("hasRole('ADMIN')")
public class FacilityController {
    private final FacilityService facilities;

    @GetMapping
    public ResponseEntity<CommonResponse<List<Facility>>> list() {
        return CommonResponse.of(HttpStatus.OK, "OK", facilities.list());
    }

    @PostMapping
    public ResponseEntity<CommonResponse<Facility>> create(@Valid @RequestBody FacilityRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Facility created", facilities.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CommonResponse<Facility>> update(@PathVariable UUID id, @Valid @RequestBody FacilityRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Facility updated", facilities.update(id, request));
    }
}
