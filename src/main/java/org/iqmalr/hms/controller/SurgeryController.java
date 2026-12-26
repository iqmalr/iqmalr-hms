package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.entity.SurgeryBooking;
import org.iqmalr.hms.entity.Theatre;
import org.iqmalr.hms.model.request.SurgeryBookingRequest;
import org.iqmalr.hms.model.request.TheatreRequest;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.service.SurgeryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Tag(name = "Operating theatre")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class SurgeryController {
    private final SurgeryService surgery;

    @GetMapping("/theatres")
    public ResponseEntity<CommonResponse<List<Theatre>>> theatres() {
        return CommonResponse.of(HttpStatus.OK, "OK", surgery.listTheatres());
    }

    @PostMapping("/theatres")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Theatre>> createTheatre(@Valid @RequestBody TheatreRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Theatre created", surgery.createTheatre(request.name()));
    }

    @PutMapping("/orders/{orderId}/theatre-booking")
    @PreAuthorize("hasAnyRole('NURSE', 'DOCTOR')")
    public ResponseEntity<CommonResponse<SurgeryBooking>> book(@PathVariable UUID orderId,
                                                               @Valid @RequestBody SurgeryBookingRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Surgery booked", surgery.book(orderId, request));
    }

    @GetMapping("/theatre-schedule")
    @PreAuthorize("hasAnyRole('NURSE', 'DOCTOR', 'ADMIN')")
    public ResponseEntity<CommonResponse<List<SurgeryBooking>>> schedule(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return CommonResponse.of(HttpStatus.OK, "OK", surgery.schedule(date));
    }
}
