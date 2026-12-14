package com.twistercambodia.karasbackend.sale.specification;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import com.twistercambodia.karasbackend.sale.dto.SaleFilter;
import com.twistercambodia.karasbackend.sale.entity.PaymentType;
import com.twistercambodia.karasbackend.sale.entity.Sale;
import com.twistercambodia.karasbackend.sale.entity.SaleStatus;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;

public class SaleSpecification {
    public static final String CREATEDAT = "createdAt";
    public static final String CUSTOMER = "customer";
    public static final String USER = "user";
    public static final String VEHICLE = "vehicle";
    public static final String PAYMENTTYPE = "paymentType";
    public static final String SALESTATUS = "status";
    public static final String ID = "id";
    public static final String NAME = "name";
    public static final String MAKEANDMODEL = "makeAndModel";
    public static final String PLATENUMBER = "plateNumber";

    private SaleSpecification() {}

    public static Specification<Sale> filterBy(SaleFilter saleFilter) {
        return Specification
                .where(hasCreatedAtGreaterThan(saleFilter.getCreatedAtFrom()))
                .and(hasCreatedAtLessThan(saleFilter.getCreatedAtTo()))
                .and(hasCustomerId(saleFilter.getCustomerId()))
                .and(hasUserId(saleFilter.getUserId()))
                .and(hasVehicleId(saleFilter.getVehicleId()))
                .and(hasPaymentType(saleFilter.getPaymentType()))
                .and(hasSaleStatus(saleFilter.getStatus()))
                .and(matchesQuery(saleFilter.getQ()));
    }

    /**
     * Free-text search used by the sales list and the POS. Every word must match
     * somewhere (customer name/phone, vehicle model/plate, invoice number), so
     * "dara 2A" narrows instead of widening. Plates and phones are compared with
     * spaces and dashes removed; "GR-00000207", "00000207" and "207" all find sale 207.
     * Left joins keep sales without a customer or vehicle searchable by invoice.
     */
    private static Specification<Sale> matchesQuery(String q) {
        return (root, query, cb) -> {
            if (q == null || q.isBlank()) {
                return cb.conjunction();
            }

            var customer = root.join(CUSTOMER, jakarta.persistence.criteria.JoinType.LEFT);
            var vehicle = root.join(VEHICLE, jakarta.persistence.criteria.JoinType.LEFT);

            var plate = compact(cb, cb.lower(vehicle.get(PLATENUMBER)));
            var contact = compact(cb, cb.lower(customer.get("contact")));

            List<Predicate> all = new ArrayList<>();
            for (String raw : q.trim().toLowerCase().split("\\s+")) {
                String like = "%" + escape(raw) + "%";
                String compactLike = "%" + escape(raw.replace("-", "")) + "%";

                Long invoice = invoiceNumber(raw);
                if (invoice != null && raw.startsWith("gr")) {
                    // Explicit invoice number: don't also match plates/phones.
                    all.add(cb.equal(root.get(ID), invoice));
                    continue;
                }

                List<Predicate> any = new ArrayList<>();
                any.add(cb.like(cb.lower(customer.get(NAME)), like, '\\'));
                any.add(cb.like(cb.lower(vehicle.get(MAKEANDMODEL)), like, '\\'));
                any.add(cb.like(plate, compactLike, '\\'));
                any.add(cb.like(contact, compactLike, '\\'));

                if (invoice != null) {
                    any.add(cb.equal(root.get(ID), invoice));
                }
                all.add(cb.or(any.toArray(new Predicate[0])));
            }
            return cb.and(all.toArray(new Predicate[0]));
        };
    }

    private static Expression<String> compact(CriteriaBuilder cb, Expression<String> e) {
        Expression<String> noDash = cb.function("replace", String.class, e, cb.literal("-"), cb.literal(""));
        return cb.function("replace", String.class, noDash, cb.literal(" "), cb.literal(""));
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /** "gr-00000207" / "gr00000207" / "00000207" / "207" -> 207; anything else -> null. */
    static Long invoiceNumber(String token) {
        String t = token.toLowerCase().replaceFirst("^gr-?", "");
        if (!t.matches("\\d{1,12}")) return null;
        try {
            return Long.parseLong(t);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Specification<Sale> hasCreatedAtGreaterThan(Instant createdAtFrom) {
        return (root, query, cb) -> createdAtFrom == null ?
                cb.conjunction()
                :
                cb.greaterThan(root.get(CREATEDAT), createdAtFrom);
    }

    private static Specification<Sale> hasCreatedAtLessThan(Instant createdAtTo) {
        return (root, query, cb) -> createdAtTo == null ?
                cb.conjunction()
                :
                cb.lessThan(root.get(CREATEDAT), createdAtTo);
    }

    private static Specification<Sale> hasCustomerId(String customerId) {
        return (root, query, cb) -> customerId == null ?
                cb.conjunction()
                :
                cb.equal(root.get(CUSTOMER).get(ID), customerId);
    }

    private static Specification<Sale> hasUserId(String userId) {
        return (root, query, cb) -> userId == null ?
                cb.conjunction()
                :
                cb.equal(root.get(USER).get(ID), userId);
    }

    private static Specification<Sale> hasVehicleId(String vehicleId) {
        return (root, query, cb) ->vehicleId == null ?
                cb.conjunction()
                :
                cb.equal(root.get(VEHICLE).get(ID), vehicleId);
    }

    private static Specification<Sale> hasPaymentType(PaymentType paymentType) {
        return (root, query, cb) -> paymentType == null ?
                cb.conjunction()
                :
                cb.equal(root.get(PAYMENTTYPE), paymentType);
    }

    private static Specification<Sale> hasSaleStatus(SaleStatus saleStatus) {
        return (root, query, cb) -> saleStatus == null ?
                cb.conjunction()
                :
                cb.equal(root.get(SALESTATUS), saleStatus);
    }
}
