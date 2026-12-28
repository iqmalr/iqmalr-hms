package org.iqmalr.hms.repository;

import org.iqmalr.hms.constant.ShiftType;
import org.iqmalr.hms.entity.StaffShift;
import org.iqmalr.hms.model.response.RosterEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface StaffShiftRepository extends JpaRepository<StaffShift, UUID> {
    boolean existsByUserIdAndShiftDateAndShift(UUID userId, LocalDate shiftDate, ShiftType shift);

    @Query("""
            select new org.iqmalr.hms.model.response.RosterEntry(s.id, s.shiftDate, s.shift, u.id, u.username)
            from StaffShift s
            join UserAccount u on u.id = s.userId
            where s.shiftDate between :from and :to
            order by s.shiftDate, s.shift, u.username""")
    List<RosterEntry> roster(LocalDate from, LocalDate to);
}
