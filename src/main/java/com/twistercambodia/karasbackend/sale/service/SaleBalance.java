package com.twistercambodia.karasbackend.sale.service;

import com.twistercambodia.karasbackend.inventory.entity.Unit;
import com.twistercambodia.karasbackend.maintenance.entity.MaintenanceAutoService;
import com.twistercambodia.karasbackend.sale.entity.Item;
import com.twistercambodia.karasbackend.sale.entity.Sale;
import com.twistercambodia.karasbackend.sale.entity.SaleStatus;

/** Sale money in cents, worked out the same way the app shows it. */
public final class SaleBalance {
    private SaleBalance() {}

    /** Items + services − sale discount. Per-litre and per-pack prices are divided by the unit size. */
    public static long total(Sale sale) {
        long total = 0;
        if (sale.getItems() != null) {
            for (Item i : sale.getItems()) {
                Unit u = i.getUnit();
                boolean variable = u != null && u.getProduct() != null && u.getProduct().isVariable();
                long per = u == null || variable || u.getToBaseUnit() == 0 ? 1000 : u.getToBaseUnit();
                total += Math.round((i.getPrice() - i.getDiscount()) * i.getQuantity() / per);
            }
        }
        if (sale.getMaintenance() != null && sale.getMaintenance().getServices() != null) {
            for (MaintenanceAutoService s : sale.getMaintenance().getServices()) {
                total += s.getPrice() - s.getDiscount();
            }
        }
        return total - sale.getDiscount();
    }

    /** What is still owed: total − deposit on a held sale, never below zero; 0 once paid. */
    public static long owed(Sale sale) {
        if (sale.getStatus() != SaleStatus.HOLD) return 0;
        return Math.max(0, total(sale) - sale.getPaidAmount());
    }
}
