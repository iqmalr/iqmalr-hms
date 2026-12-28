package org.iqmalr.hms.service;

import org.iqmalr.hms.model.response.BedOccupancy;
import org.iqmalr.hms.model.response.RevenueByType;
import org.iqmalr.hms.model.response.StockLevel;
import org.iqmalr.hms.model.response.VisitCount;

import java.time.LocalDate;
import java.util.List;

public interface ReportService {
    List<VisitCount> visits(LocalDate from, LocalDate to);

    List<BedOccupancy> bedOccupancy();

    List<RevenueByType> revenue(LocalDate from, LocalDate to);

    List<StockLevel> stock();
}
