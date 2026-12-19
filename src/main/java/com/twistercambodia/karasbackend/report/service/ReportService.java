package com.twistercambodia.karasbackend.report.service;

import com.twistercambodia.karasbackend.report.dto.ReportDto;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.time.DayOfWeek;
import java.util.*;

@Service
public class ReportService {
    public static final ZoneId SHOP_ZONE = ZoneId.of("Asia/Phnom_Penh");
    public static final Set<String> BUCKETS = Set.of("day", "week", "month");

    private final EntityManager entityManager;

    public ReportService(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** What part of the catalogue a report covers. All null = everything. */
    public record Scope(String categoryId, String subcategoryId, String productId, String unitId) {
        String sql() {
            StringBuilder b = new StringBuilder();
            if (categoryId != null) b.append(" AND sc.category_id = :categoryId");
            if (subcategoryId != null) b.append(" AND p.subcategory_id = :subcategoryId");
            if (productId != null) b.append(" AND p.id = :productId");
            if (unitId != null) b.append(" AND u.id = :unitId");
            return b.toString();
        }

        void bind(Query q) {
            if (categoryId != null) q.setParameter("categoryId", categoryId);
            if (subcategoryId != null) q.setParameter("subcategoryId", subcategoryId);
            if (productId != null) q.setParameter("productId", productId);
            if (unitId != null) q.setParameter("unitId", unitId);
        }

        boolean all() {
            return categoryId == null && subcategoryId == null && productId == null && unitId == null;
        }
    }

    /** Days for up to ~6 weeks, weeks up to ~7 months, then months. */
    public static String autoBucket(LocalDate from, LocalDate to) {
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        return days <= 45 ? "day" : days <= 210 ? "week" : "month";
    }

    // Every sold line in the period and scope, with its line total in cents.
    // A per-litre product's price is per 1000; any other size's price is per pack.
    private static final String LINES = """
            SELECT s.id AS sale_id,
                   CAST(s.created_at AT TIME ZONE 'Asia/Phnom_Penh' AS date) AS day,
                   u.id AS unit_id,
                   i.quantity AS quantity,
                   (i.price - COALESCE(i.discount, 0)) * i.quantity
                       / CASE WHEN p.variable OR u.to_base_unit = 0 THEN 1000 ELSE u.to_base_unit END AS amount
            FROM item i
            JOIN sale s ON s.id = i.sale_id
            JOIN unit u ON u.id = i.unit_id
            JOIN product p ON p.id = u.product_id
            JOIN subcategory sc ON sc.id = p.subcategory_id
            WHERE s.deleted_at IS NULL
              AND s.created_at >= :fromTs AND s.created_at < :toTs
            """;

    @Transactional(readOnly = true)
    public ReportDto sales(LocalDate from, LocalDate to, String bucket, Scope scope) {
        if (to.isBefore(from)) throw new IllegalArgumentException("to is before from");
        if (ChronoUnit.DAYS.between(from, to) > 3 * 366) throw new IllegalArgumentException("period is longer than 3 years");
        String b = bucket == null || bucket.isBlank() ? autoBucket(from, to) : bucket;
        if (!BUCKETS.contains(b)) throw new IllegalArgumentException("bucket must be day, week or month");

        String lines = LINES + scope.sql();
        List<ReportDto.Row> rows = rows(lines, from, to, scope);
        List<ReportDto.Point> timeline = timeline(lines, from, to, b, scope);

        long amount = 0, quantity = 0, lineCount = 0;
        for (ReportDto.Row r : rows) { amount += r.amount(); quantity += r.quantity(); lineCount += r.lines(); }
        long documents = count(lines, from, to, scope);
        // Invoice-wide discounts can't be split across items: shown once, on the whole shop.
        long discount = scope.all() ? invoiceDiscounts(from, to) : 0;

        return new ReportDto("sales", from, to, b,
                new ReportDto.Totals(amount, quantity, lineCount, documents, discount),
                timeline, rows);
    }

    private Query query(String sql, LocalDate from, LocalDate to, Scope scope) {
        Query q = entityManager.createNativeQuery(sql);
        q.setParameter("fromTs", from.atStartOfDay(SHOP_ZONE).toOffsetDateTime());
        q.setParameter("toTs", to.plusDays(1).atStartOfDay(SHOP_ZONE).toOffsetDateTime());
        if (scope != null) scope.bind(q);
        return q;
    }

    @SuppressWarnings("unchecked")
    private List<ReportDto.Row> rows(String lines, LocalDate from, LocalDate to, Scope scope) {
        String sql = """
                WITH l AS (%s)
                SELECT c.id, c.name, sc.id, sc.name, p.id, p.name, p.identifier, p.variable, p.base_unit,
                       u.id, u.name, u.to_base_unit,
                       SUM(l.quantity), COUNT(*), COUNT(DISTINCT l.sale_id), ROUND(SUM(l.amount))
                FROM l
                JOIN unit u ON u.id = l.unit_id
                JOIN product p ON p.id = u.product_id
                JOIN subcategory sc ON sc.id = p.subcategory_id
                JOIN category c ON c.id = sc.category_id
                GROUP BY c.id, c.name, sc.id, sc.name, p.id, p.name, p.identifier, p.variable, p.base_unit,
                         u.id, u.name, u.to_base_unit
                ORDER BY ROUND(SUM(l.amount)) DESC
                """.formatted(lines);
        List<Object[]> out = query(sql, from, to, scope).getResultList();
        List<ReportDto.Row> rows = new ArrayList<>(out.size());
        for (Object[] r : out) {
            rows.add(new ReportDto.Row(
                    (String) r[0], trim(r[1]), (String) r[2], trim(r[3]),
                    (String) r[4], trim(r[5]), trim(r[6]),
                    Boolean.TRUE.equals(r[7]), trim(r[8]),
                    (String) r[9], trim(r[10]), num(r[11]),
                    num(r[12]), num(r[13]), num(r[14]), num(r[15])
            ));
        }
        return rows;
    }

    @SuppressWarnings("unchecked")
    private List<ReportDto.Point> timeline(String lines, LocalDate from, LocalDate to, String bucket, Scope scope) {
        String sql = """
                WITH l AS (%s)
                SELECT CAST(date_trunc('%s', l.day) AS date), ROUND(SUM(l.amount)), SUM(l.quantity),
                       COUNT(*), COUNT(DISTINCT l.sale_id)
                FROM l GROUP BY 1 ORDER BY 1
                """.formatted(lines, bucket);
        Map<LocalDate, ReportDto.Point> found = new HashMap<>();
        for (Object[] r : (List<Object[]>) query(sql, from, to, scope).getResultList()) {
            LocalDate start = date(r[0]);
            found.put(start, new ReportDto.Point(start, num(r[1]), num(r[2]), num(r[3]), num(r[4])));
        }
        // Every bucket in the period, empty ones included, so the chart shows quiet days.
        List<ReportDto.Point> points = new ArrayList<>();
        for (LocalDate d = start(from, bucket); !d.isAfter(to); d = next(d, bucket)) {
            points.add(found.getOrDefault(d, new ReportDto.Point(d, 0, 0, 0, 0)));
        }
        return points;
    }

    private long count(String lines, LocalDate from, LocalDate to, Scope scope) {
        String sql = "WITH l AS (%s) SELECT COUNT(DISTINCT l.sale_id) FROM l".formatted(lines);
        return num(query(sql, from, to, scope).getSingleResult());
    }

    private long invoiceDiscounts(LocalDate from, LocalDate to) {
        String sql = """
                SELECT COALESCE(SUM(s.discount), 0) FROM sale s
                WHERE s.deleted_at IS NULL AND s.created_at >= :fromTs AND s.created_at < :toTs
                """;
        return num(query(sql, from, to, null).getSingleResult());
    }

    static LocalDate start(LocalDate d, String bucket) {
        return switch (bucket) {
            case "week" -> d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case "month" -> d.withDayOfMonth(1);
            default -> d;
        };
    }

    static LocalDate next(LocalDate d, String bucket) {
        return switch (bucket) {
            case "week" -> d.plusWeeks(1);
            case "month" -> d.plusMonths(1);
            default -> d.plusDays(1);
        };
    }

    private static long num(Object o) {
        return o == null ? 0 : Math.round(((Number) o).doubleValue());
    }

    private static String trim(Object o) {
        return o == null ? null : o.toString().trim();
    }

    private static LocalDate date(Object o) {
        if (o instanceof LocalDate d) return d;
        if (o instanceof Date d) return d.toLocalDate();
        return LocalDate.parse(o.toString().substring(0, 10));
    }
}
