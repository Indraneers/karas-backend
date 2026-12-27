package com.twistercambodia.karasbackend;

import com.twistercambodia.karasbackend.sale.entity.InvoiceCounter;
import com.twistercambodia.karasbackend.sale.entity.Sale;
import com.twistercambodia.karasbackend.sale.repository.InvoiceCounterRepository;
import com.twistercambodia.karasbackend.sale.service.InvoiceNumberService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class InvoiceNumberServiceTests {
    private InvoiceNumberService service;

    @BeforeEach
    public void setup() {
        InvoiceCounter counter = new InvoiceCounter();
        InvoiceCounterRepository repository = mock(InvoiceCounterRepository.class);
        when(repository.findByIdForUpdate(any())).thenReturn(Optional.of(counter));
        this.service = new InvoiceNumberService(repository, "2027-01");
    }

    @Test
    public void beforeTheFirstMonth_hasNoMonthlyNumber() {
        // 31 Dec 23:59:59 in Phnom Penh
        assertNull(service.next(Instant.parse("2026-12-31T16:59:59Z")));
    }

    @Test
    public void countsUpAndRestartsAtMidnightInPhnomPenh() {
        assertEquals(1L, service.next(Instant.parse("2026-12-31T17:00:00Z")));
        assertEquals(2L, service.next(Instant.parse("2027-01-31T16:59:59Z")));
        assertEquals(1L, service.next(Instant.parse("2027-01-31T17:00:00Z")));
        assertEquals(2L, service.next(Instant.parse("2027-02-10T03:00:00Z")));
    }

    @Test
    public void invoiceShowsTheSaleIdUntilItHasItsOwnNumber() {
        Sale sale = new Sale();
        sale.setId(155632L);
        assertEquals("GR-00155632", sale.getFormattedInvoiceNumber());

        sale.setInvoiceNumber(1L);
        assertEquals("GR-00000001", sale.getFormattedInvoiceNumber());
        assertEquals("GR-00155632", sale.getFormattedId());
    }
}
