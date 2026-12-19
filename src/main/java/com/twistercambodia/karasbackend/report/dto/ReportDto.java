package com.twistercambodia.karasbackend.report.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * One report: a timeline and one row per size, for a period and an optional scope.
 * Sales fill it today; restock and stock movement reuse the same shape, so the
 * page, the print and the Excel export work for every kind.
 *
 * Quantities are thousandths of the product's base unit (1000 = 1 L or 1 piece).
 * Amounts are cents.
 */
public record ReportDto(
        String kind,
        LocalDate from,
        LocalDate to,
        String bucket,
        Totals totals,
        List<Point> timeline,
        List<Row> rows
) {
    public record Totals(long amount, long quantity, long lines, long documents, long discount) {}

    /** start is the first day of the bucket (Monday for weeks). */
    public record Point(LocalDate start, long amount, long quantity, long lines, long documents) {}

    public record Row(
            String categoryId, String categoryName,
            String subcategoryId, String subcategoryName,
            String productId, String productName, String productIdentifier,
            boolean variable, String baseUnit,
            String unitId, String unitName, long toBaseUnit,
            long quantity, long lines, long documents, long amount
    ) {}
}
