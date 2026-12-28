package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.entity.StaffShift;
import org.iqmalr.hms.model.request.StaffShiftRequest;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.model.response.RosterEntry;
import org.iqmalr.hms.service.StaffShiftService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Tag(name = "Staff shift")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/staff-shifts")
public class StaffShiftController {
    private static final String ADMIN = "hasRole('ADMIN')";

    private final StaffShiftService shifts;

    @PostMapping
    @PreAuthorize(ADMIN)
    public ResponseEntity<CommonResponse<StaffShift>> assign(@Valid @RequestBody StaffShiftRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Shift assigned", shifts.assign(request));
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<CommonResponse<List<RosterEntry>>> roster(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return CommonResponse.of(HttpStatus.OK, "OK", shifts.roster(from, to));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(ADMIN)
    public ResponseEntity<CommonResponse<Void>> remove(@PathVariable UUID id) {
        shifts.remove(id);
        return CommonResponse.of(HttpStatus.OK, "Shift removed", null);
    }
}
