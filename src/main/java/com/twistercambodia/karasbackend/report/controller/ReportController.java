package com.twistercambodia.karasbackend.report.controller;

import com.twistercambodia.karasbackend.report.dto.ReportDto;
import com.twistercambodia.karasbackend.report.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;

@RestController
@RequestMapping("reports")
public class ReportController {
    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    /** Sales by item over a period; from and to are shop dates, both included. */
    @GetMapping("sales")
    public ReportDto sales(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String bucket,
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String subcategoryId,
            @RequestParam(required = false) String productId,
            @RequestParam(required = false) String unitId
    ) {
        try {
            return reportService.sales(from, to, bucket,
                    new ReportService.Scope(blank(categoryId), blank(subcategoryId), blank(productId), blank(unitId)));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
