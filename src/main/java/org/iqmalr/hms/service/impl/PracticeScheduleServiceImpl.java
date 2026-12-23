package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.iqmalr.hms.service.PracticeScheduleService;
import java.util.List;
import java.util.UUID;
import org.iqmalr.hms.entity.PracticeSchedule;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.ScheduleRequest;
import org.iqmalr.hms.repository.DepartmentRepository;
import org.iqmalr.hms.repository.PracticeScheduleRepository;
import org.iqmalr.hms.repository.PractitionerRepository;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PracticeScheduleServiceImpl implements PracticeScheduleService {
    private static final UUID NONE = new UUID(0, 0);

    private final PracticeScheduleRepository schedules;
    private final PractitionerRepository practitioners;
    private final DepartmentRepository departments;

    @Override
    public List<PracticeSchedule> list(UUID departmentId) {
        return departmentId == null ? schedules.findAll() : schedules.findByDepartmentId(departmentId);
    }

    @Override
    @Transactional
    public PracticeSchedule create(ScheduleRequest request) {
        return schedules.save(apply(new PracticeSchedule(), request));
    }

    @Override
    @Transactional
    public PracticeSchedule update(UUID id, ScheduleRequest request) {
        return schedules.save(apply(find(id), request));
    }

    @Override
    public void delete(UUID id) {
        schedules.delete(find(id));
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
