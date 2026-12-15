package com.twistercambodia.karasbackend.inventory.dto;

import com.twistercambodia.karasbackend.inventory.entity.RestockItem;
import com.twistercambodia.karasbackend.inventory.enums.StockUpdate;

public class RestockItemResponseDto {
    private final String id;
    private final UnitResponseDto unit;
    private final int quantity;
    private final StockUpdate status;
    private final Long stockBefore;

    public RestockItemResponseDto(RestockItem restockItem, UnitResponseDto unit) {
        this.id = restockItem.getId();
        this.unit = unit;
        this.quantity = restockItem.getQuantity();
        this.status = restockItem.getStatus();
        this.stockBefore = restockItem.getStockBefore();
    }

    public String getId() {
        return id;
    }

    public UnitResponseDto getUnit() {
        return unit;
    }

    public int getQuantity() {
        return quantity;
    }

    public StockUpdate getStatus() {
        return status;
    }

    /** Stock before this line was applied; null on rows saved before it was recorded. */
    public Long getStockBefore() {
        return stockBefore;
    }
}
