package org.iqmalr.hms.controller;

import org.iqmalr.hms.service.PracticeScheduleService;
import org.iqmalr.hms.model.request.ScheduleRequest;
import org.iqmalr.hms.entity.PracticeSchedule;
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

@Tag(name = "Practice schedules")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/practice-schedules")
public class PracticeScheduleController {
    private final PracticeScheduleService schedules;

    @GetMapping
    public ResponseEntity<CommonResponse<List<PracticeSchedule>>> list(@RequestParam(required = false) UUID departmentId) {
        return CommonResponse.of(HttpStatus.OK, "OK",
                schedules.list(departmentId));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<PracticeSchedule>> create(@Valid @RequestBody ScheduleRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Schedule created", schedules.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<PracticeSchedule>> update(@PathVariable UUID id, @Valid @RequestBody ScheduleRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Schedule updated", schedules.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Void>> delete(@PathVariable UUID id) {
        schedules.delete(id);
        return CommonResponse.of(HttpStatus.OK, "Schedule deleted", null);
    }
}
