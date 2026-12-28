package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.BedOccupancy;
import org.iqmalr.hms.model.response.VisitCount;
import org.iqmalr.hms.repository.EncounterRepository;
import org.iqmalr.hms.repository.WardRepository;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.service.ReportService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {
    private final EncounterRepository encounters;
    private final WardRepository wards;

    @Override
    @Transactional(readOnly = true)
    public List<VisitCount> visits(LocalDate from, LocalDate to) {
        return encounters.countVisits(orToday(from), orToday(to));
    }

    @Override
    @Transactional(readOnly = true)
    public List<BedOccupancy> bedOccupancy() {
        return wards.occupancy();
    }

    private static LocalDate orToday(LocalDate date) {
        return date == null ? Current.today() : date;
    }
}
