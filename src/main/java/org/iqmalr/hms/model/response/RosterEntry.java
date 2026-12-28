package org.iqmalr.hms.model.response;

import org.iqmalr.hms.constant.ShiftType;

import java.time.LocalDate;
import java.util.UUID;

public record RosterEntry(UUID id, LocalDate date, ShiftType shift, UUID userId, String username) {
}
