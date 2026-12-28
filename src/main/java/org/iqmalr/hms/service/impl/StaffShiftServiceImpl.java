package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.entity.StaffShift;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.StaffShiftRequest;
import org.iqmalr.hms.model.response.RosterEntry;
import org.iqmalr.hms.repository.StaffShiftRepository;
import org.iqmalr.hms.repository.UserAccountRepository;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.service.StaffShiftService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class StaffShiftServiceImpl implements StaffShiftService {
    private final StaffShiftRepository shifts;
    private final UserAccountRepository users;

    @Override
    @Transactional
    public StaffShift assign(StaffShiftRequest request) {
        UUID facilityId = Current.requireFacility();
        users.findById(request.userId())
                .filter(user -> user.getFacilityIds().contains(facilityId))
                .orElseThrow(() -> ApiException.notFound("User"));
        if (shifts.existsByUserIdAndShiftDateAndShift(request.userId(), request.date(), request.shift())) {
            throw ApiException.conflict("User is already assigned to this shift");
        }
        StaffShift shift = new StaffShift();
        shift.setUserId(request.userId());
        shift.setShiftDate(request.date());
        shift.setShift(request.shift());
        return shifts.save(shift);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RosterEntry> roster(LocalDate from, LocalDate to) {
        return shifts.roster(from == null ? Current.today() : from, to == null ? Current.today() : to);
    }

    @Override
    @Transactional
    public void remove(UUID id) {
        shifts.delete(shifts.findById(id).orElseThrow(() -> ApiException.notFound("Staff shift")));
    }
}
