package org.iqmalr.hms.controller;

import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.entity.EncounterStatusHistory;
import org.iqmalr.hms.service.EncounterService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.CommonResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Tag(name = "Encounters")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/encounters")
public class EncounterController {
    private final EncounterService encounterService;

    public record RegisterRequest(@NotNull UUID patientId, @NotNull UUID scheduleId, @NotNull LocalDate visitDate) {
    }

    public record CancelRequest(@NotBlank @Size(max = 500) String reason) {
    }

    @PostMapping
    @PreAuthorize("hasRole('REGISTRATION')")
    public ResponseEntity<CommonResponse<Encounter>> register(@Valid @RequestBody RegisterRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Encounter registered",
                encounterService.register(request.patientId(), request.scheduleId(), request.visitDate()));
    }

    @GetMapping("/queue")
    public ResponseEntity<CommonResponse<List<Encounter>>> queue(
            @RequestParam UUID departmentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return CommonResponse.of(HttpStatus.OK, "OK", encounterService.queue(departmentId, date));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CommonResponse<Encounter>> get(@PathVariable UUID id) {
        return CommonResponse.of(HttpStatus.OK, "OK", encounterService.get(id));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<List<EncounterStatusHistory>>> history(@PathVariable UUID id) {
        return CommonResponse.of(HttpStatus.OK, "OK", encounterService.history(id));
    }

    @PostMapping("/{id}/check-in")
    @PreAuthorize("hasAnyRole('REGISTRATION', 'NURSE')")
    public ResponseEntity<CommonResponse<Encounter>> checkIn(@PathVariable UUID id) {
        return CommonResponse.of(HttpStatus.OK, "Patient checked in", encounterService.transition(id, EncounterStatus.WAITING, null));
    }

    @PostMapping("/{id}/call")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<CommonResponse<Encounter>> call(@PathVariable UUID id) {
        return CommonResponse.of(HttpStatus.OK, "Patient called", encounterService.transition(id, EncounterStatus.IN_CONSULTATION, null));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('REGISTRATION', 'ADMIN')")
    public ResponseEntity<CommonResponse<Encounter>> cancel(@PathVariable UUID id, @Valid @RequestBody CancelRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Encounter cancelled", encounterService.transition(id, EncounterStatus.CANCELLED, request.reason()));
    }
}
