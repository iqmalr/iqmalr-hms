package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.StaffShift;
import org.iqmalr.hms.model.request.StaffShiftRequest;
import org.iqmalr.hms.model.response.RosterEntry;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface StaffShiftService {
    StaffShift assign(StaffShiftRequest request);

    List<RosterEntry> roster(LocalDate from, LocalDate to);

    void remove(UUID id);
}
