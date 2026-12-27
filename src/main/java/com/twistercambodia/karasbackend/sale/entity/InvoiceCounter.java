package com.twistercambodia.karasbackend.sale.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "invoice_counter")
public class InvoiceCounter {
    public static final int SINGLETON_ID = 1;

    @Id
    private Integer id = SINGLETON_ID;

    // month being counted, e.g. 2027-01
    @Column(nullable = false, length = 7)
    private String period = "";

    @Column(nullable = false)
    private long lastNumber;

    public long next(String currentPeriod) {
        if (!currentPeriod.equals(period)) {
            period = currentPeriod;
            lastNumber = 0;
        }
        return ++lastNumber;
    }
}
