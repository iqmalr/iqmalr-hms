package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.BedOccupancy;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.model.response.RevenueByType;
import org.iqmalr.hms.model.response.StockLevel;
import org.iqmalr.hms.model.response.VisitCount;
import org.iqmalr.hms.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "Report")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/reports")
@PreAuthorize("hasRole('ADMIN')")
public class ReportController {
    private final ReportService reports;

    @GetMapping("/visits")
    public ResponseEntity<CommonResponse<List<VisitCount>>> visits(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return CommonResponse.of(HttpStatus.OK, "OK", reports.visits(from, to));
    }

    @GetMapping("/bed-occupancy")
    public ResponseEntity<CommonResponse<List<BedOccupancy>>> bedOccupancy() {
        return CommonResponse.of(HttpStatus.OK, "OK", reports.bedOccupancy());
    }

    @GetMapping("/revenue")
    public ResponseEntity<CommonResponse<List<RevenueByType>>> revenue(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return CommonResponse.of(HttpStatus.OK, "OK", reports.revenue(from, to));
    }

    @GetMapping("/stock")
    public ResponseEntity<CommonResponse<List<StockLevel>>> stock() {
        return CommonResponse.of(HttpStatus.OK, "OK", reports.stock());
    }
}
