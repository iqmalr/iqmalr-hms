package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.UUID;

public record ScheduleRequest(@NotNull UUID practitionerId,
                              @NotNull UUID departmentId,
                              @NotNull DayOfWeek dayOfWeek,
                              @NotNull LocalTime startTime,
                              @NotNull LocalTime endTime,
                              @Min(1) int quota) {
}
