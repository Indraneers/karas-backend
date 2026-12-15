package com.twistercambodia.karasbackend.inventory.enums;

public enum StockUpdate {
    RESTOCK,
    SALE,
    DEDUCT,
    LOST,
    /** The quantity is what is on the shelf, not a change. Stored by position: only append. */
    COUNT
}
