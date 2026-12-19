package com.twistercambodia.karasbackend.report;

import com.twistercambodia.karasbackend.report.service.ReportService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReportBucketTest {
    @Test
    void autoBucket_picksDaysWeeksThenMonths() {
        LocalDate from = LocalDate.of(2026, 1, 1);
        assertEquals("day", ReportService.autoBucket(from, from));
        assertEquals("day", ReportService.autoBucket(from, from.plusDays(44)));
        assertEquals("week", ReportService.autoBucket(from, from.plusDays(45)));
        assertEquals("week", ReportService.autoBucket(from, from.plusDays(209)));
        assertEquals("month", ReportService.autoBucket(from, from.plusDays(210)));
    }
}
