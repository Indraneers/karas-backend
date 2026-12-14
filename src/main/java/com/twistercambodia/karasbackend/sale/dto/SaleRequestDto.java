package com.twistercambodia.karasbackend.sale.dto;

import com.twistercambodia.karasbackend.maintenance.dto.MaintenanceDto;
import com.twistercambodia.karasbackend.sale.entity.PaymentType;
import com.twistercambodia.karasbackend.sale.entity.Sale;
import com.twistercambodia.karasbackend.sale.entity.SaleStatus;

import java.util.List;
import java.util.stream.Collectors;

public class SaleRequestDto {
    private String id;
    private String dueAt;
    // when the sale happened; blank means now (back-entering paper receipts)
    private String createdAt;
    private String requestId;
    private int discount;
    private List<ItemRequestDto> items;
    private MaintenanceDto maintenance;
    private String userId;
    private String customerId;
    private String vehicleId;
    private SaleStatus status;
    private PaymentType paymentType;
    private Integer mileage;
    private int paidAmount;

    public SaleRequestDto() {}

    public SaleRequestDto(Sale sale) {
        this.id = sale.getFormattedId();
        this.dueAt = sale.getDueAt().toString();
        this.discount = sale.getDiscount();

        this.items = sale.getItems()
                .stream()
                .map(ItemRequestDto::new)
                .collect(Collectors.toList());

        if (sale.getMaintenance() != null) {
            this.maintenance = new MaintenanceDto(sale.getMaintenance());
        }

        this.userId = sale.getUser().getId();
        this.customerId = sale.getCustomer().getId();
        this.vehicleId = sale.getVehicle().getId();
        this.status = sale.getStatus();
        this.paymentType = sale.getPaymentType();
        this.mileage = sale.getMileage();
        this.paidAmount = sale.getPaidAmount();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getDueAt() {
        return dueAt;
    }

    public void setDueAt(String dueAt) {
        this.dueAt = dueAt;
    }

    public int getDiscount() {
        return discount;
    }

    public void setDiscount(int discount) {
        this.discount = discount;
    }

    public List<ItemRequestDto> getItems() {
        return items;
    }

    public void setItems(List<ItemRequestDto> items) {
        this.items = items;
    }

    public MaintenanceDto getMaintenance() {
        return maintenance;
    }

    public void setMaintenance(MaintenanceDto maintenance) {
        this.maintenance = maintenance;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getCustomerId() {
        return customerId;
    }

    public void setCustomerId(String customerId) {
        this.customerId = customerId;
    }

    public String getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(String vehicleId) {
        this.vehicleId = vehicleId;
    }

    public SaleStatus getStatus() {
        return status;
    }

    public void setStatus(SaleStatus status) {
        this.status = status;
    }

    public PaymentType getPaymentType() {
        return paymentType;
    }

    public void setPaymentType(PaymentType paymentType) {
        this.paymentType = paymentType;
    }

    @Override
    public String toString() {
        return "SaleRequestDto{" +
                "id='" + id + '\'' +
                ", dueDate='" + dueAt + '\'' +
                ", discount=" + discount +
                ", items=" + items +
                ", maintenance=" + maintenance +
                ", userId='" + userId + '\'' +
                ", customerId='" + customerId + '\'' +
                ", vehicleId='" + vehicleId + '\'' +
                ", status=" + status +
                ", paymentType=" + paymentType +
                '}';
    }

    public Integer getMileage() {
        return mileage;
    }

    public void setMileage(Integer mileage) {
        this.mileage = mileage;
    }

    public int getPaidAmount() {
        return paidAmount;
    }

    public void setPaidAmount(int paidAmount) {
        this.paidAmount = paidAmount;
    }
}
