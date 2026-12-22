package org.iqmalr.hms.controller;

import org.iqmalr.hms.entity.PracticeSchedule;
import org.iqmalr.hms.repository.DepartmentRepository;
import org.iqmalr.hms.repository.PracticeScheduleRepository;
import org.iqmalr.hms.repository.PractitionerRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.response.CommonResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@Tag(name = "Practice schedules")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/practice-schedules")
public class PracticeScheduleController {
    private static final UUID NONE = new UUID(0, 0);

    private final PracticeScheduleRepository schedules;
    private final PractitionerRepository practitioners;
    private final DepartmentRepository departments;

    public record ScheduleRequest(@NotNull UUID practitionerId,
                                  @NotNull UUID departmentId,
                                  @NotNull DayOfWeek dayOfWeek,
                                  @NotNull LocalTime startTime,
                                  @NotNull LocalTime endTime,
                                  @Min(1) int quota) {
    }

    @GetMapping
    public ResponseEntity<CommonResponse<List<PracticeSchedule>>> list(@RequestParam(required = false) UUID departmentId) {
        return CommonResponse.of(HttpStatus.OK, "OK",
                departmentId == null ? schedules.findAll() : schedules.findByDepartmentId(departmentId));
    }

    @PostMapping
    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<PracticeSchedule>> create(@Valid @RequestBody ScheduleRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Schedule created", schedules.save(apply(new PracticeSchedule(), request)));
    }

    @PutMapping("/{id}")
    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<PracticeSchedule>> update(@PathVariable UUID id, @Valid @RequestBody ScheduleRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Schedule updated", schedules.save(apply(find(id), request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Void>> delete(@PathVariable UUID id) {
        schedules.delete(find(id));
        return CommonResponse.of(HttpStatus.OK, "Schedule deleted", null);
    }

    private PracticeSchedule find(UUID id) {
        return schedules.findById(id).orElseThrow(() -> ApiException.notFound("Schedule"));
    }

    private PracticeSchedule apply(PracticeSchedule schedule, ScheduleRequest request) {
        if (!request.startTime().isBefore(request.endTime())) {
            throw ApiException.badRequest("startTime must be before endTime");
        }
        if (!departments.existsById(request.departmentId())) {
            throw ApiException.notFound("Department");
        }
        practitioners.lockById(request.practitionerId()).orElseThrow(() -> ApiException.notFound("Practitioner"));
        UUID excludedId = schedule.getId() == null ? NONE : schedule.getId();
        if (schedules.countOverlapping(request.practitionerId(), request.dayOfWeek().name(),
                request.startTime(), request.endTime(), excludedId) > 0) {
            throw ApiException.conflict("The practitioner already has a schedule that overlaps this time");
        }
        schedule.setPractitionerId(request.practitionerId());
        schedule.setDepartmentId(request.departmentId());
        schedule.setDayOfWeek(request.dayOfWeek());
        schedule.setStartTime(request.startTime());
        schedule.setEndTime(request.endTime());
        schedule.setQuota(request.quota());
        return schedule;
    }
}
