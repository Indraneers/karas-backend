package com.twistercambodia.karasbackend.sale.dto;

import com.twistercambodia.karasbackend.inventory.dto.UnitResponseDto;
import com.twistercambodia.karasbackend.sale.entity.Item;
import org.modelmapper.ModelMapper;

public class ItemResponseDto {
    private String id;
    private double price;
    private int quantity;
    private double discount;
    private UnitResponseDto unit;
    private UnitResponseDto stockUnit;

    public ItemResponseDto() {}

    public ItemResponseDto(Item item) {
        this.id = item.getId();
        this.price = item.getPrice();
        this.quantity = item.getQuantity();;
        this.discount = item.getDiscount();
        this.unit = new UnitResponseDto(item.getUnit());
        this.stockUnit = item.getStockUnit() == null ? null : new UnitResponseDto(item.getStockUnit());
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public double getPrice() {
        return price;
    }

    public void setPrice(double price) {
        this.price = price;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public double getDiscount() {
        return discount;
    }

    public void setDiscount(double discount) {
        this.discount = discount;
    }

    public UnitResponseDto getUnit() {
        return unit;
    }

    public void setUnit(UnitResponseDto unit) {
        this.unit = unit;
    }

    public UnitResponseDto getStockUnit() {
        return stockUnit;
    }

    public void setStockUnit(UnitResponseDto stockUnit) {
        this.stockUnit = stockUnit;
    }
}
