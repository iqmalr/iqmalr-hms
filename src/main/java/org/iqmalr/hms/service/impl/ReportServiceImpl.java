package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.VisitCount;
import org.iqmalr.hms.repository.EncounterRepository;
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

    @Override
    @Transactional(readOnly = true)
    public List<VisitCount> visits(LocalDate from, LocalDate to) {
        return encounters.countVisits(orToday(from), orToday(to));
    }

    private static LocalDate orToday(LocalDate date) {
        return date == null ? Current.today() : date;
    }
}
