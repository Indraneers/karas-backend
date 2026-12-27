package com.twistercambodia.karasbackend.sale.service;

import com.twistercambodia.karasbackend.sale.entity.InvoiceCounter;
import com.twistercambodia.karasbackend.sale.repository.InvoiceCounterRepository;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;

/** Hands out the number printed on invoices: 1, 2, 3... starting over on the 1st of each month. */
@Service
public class InvoiceNumberService {
    // the shop's month, not the server's (UTC)
    private static final ZoneId SHOP_ZONE = ZoneId.of("Asia/Phnom_Penh");

    private final InvoiceCounterRepository repository;
    private final YearMonth startsFrom;

    public InvoiceNumberService(
            InvoiceCounterRepository repository,
            @Value("${invoice.monthly-number-from:2027-01}") String startsFrom
    ) {
        this.repository = repository;
        this.startsFrom = YearMonth.parse(startsFrom);
    }

    /** Null before the first monthly-numbered month: those invoices keep showing the sale id. */
    @Transactional
    public Long next(Instant createdAt) {
        YearMonth month = YearMonth.from(createdAt.atZone(SHOP_ZONE));
        if (month.isBefore(startsFrom)) {
            return null;
        }
        InvoiceCounter counter = repository.findByIdForUpdate(InvoiceCounter.SINGLETON_ID)
                .orElseGet(InvoiceCounter::new);
        long number = counter.next(month.toString());
        repository.save(counter);
        return number;
    }
}
