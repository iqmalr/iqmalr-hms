package org.iqmalr.hms.service;

import java.util.List;
import java.util.UUID;
import org.iqmalr.hms.entity.PracticeSchedule;
import org.iqmalr.hms.model.request.ScheduleRequest;

public interface PracticeScheduleService {
    List<PracticeSchedule> list(UUID departmentId);

    PracticeSchedule create(ScheduleRequest request);

    PracticeSchedule update(UUID id, ScheduleRequest request);

    void delete(UUID id);
}
