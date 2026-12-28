package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotNull;
import org.iqmalr.hms.constant.ShiftType;

import java.time.LocalDate;
import java.util.UUID;

public record StaffShiftRequest(@NotNull UUID userId, @NotNull LocalDate date, @NotNull ShiftType shift) {
}
