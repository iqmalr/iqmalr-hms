package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.entity.DietOrder;
import org.iqmalr.hms.model.request.DietOrderRequest;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.model.response.DietListEntry;
import org.iqmalr.hms.service.DietService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Nutrition")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class DietController {
    private static final String CARE_TEAM = "hasAnyRole('DOCTOR', 'NURSE', 'NUTRITIONIST')";

    private final DietService diets;

    @PutMapping("/encounters/{encounterId}/diet-order")
    @PreAuthorize("hasAnyRole('DOCTOR', 'NUTRITIONIST')")
    public ResponseEntity<CommonResponse<DietOrder>> order(@PathVariable UUID encounterId, @Valid @RequestBody DietOrderRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Diet ordered", diets.order(encounterId, request));
    }

    @GetMapping("/encounters/{encounterId}/diet-orders")
    @PreAuthorize(CARE_TEAM)
    public ResponseEntity<CommonResponse<List<DietOrder>>> history(@PathVariable UUID encounterId) {
        return CommonResponse.of(HttpStatus.OK, "OK", diets.history(encounterId));
    }

    @GetMapping("/diet-list")
    @PreAuthorize(CARE_TEAM)
    public ResponseEntity<CommonResponse<List<DietListEntry>>> dietList() {
        return CommonResponse.of(HttpStatus.OK, "OK", diets.dietList());
    }
}
