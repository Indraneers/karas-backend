package com.twistercambodia.karasbackend.inventory.dto;

import com.twistercambodia.karasbackend.auth.dto.UserDto;
import com.twistercambodia.karasbackend.inventory.entity.Restock;
import com.twistercambodia.karasbackend.inventory.entity.Unit;

import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Function;

public class RestockResponseDto {
    private String id;
    private List<RestockItemResponseDto> items;
    private UserDto user;
    private String note;
    private String createdAt;

    public RestockResponseDto() {}

    public RestockResponseDto(Restock restock, Function<Unit, UnitResponseDto> toUnitDto) {
        this.id = restock.getId();
        this.user = restock.getUser() == null ? null : new UserDto(restock.getUser());
        this.note = restock.getNote();
        this.createdAt = restock.getCreatedAt().toString();
        this.items = restock
                .getItems()
                .stream()
                .map((i) -> new RestockItemResponseDto(i, toUnitDto.apply(i.getUnit())))
                .toList();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public List<RestockItemResponseDto> getItems() {
        return items;
    }

    public void setItems(List<RestockItemResponseDto> items) {
        this.items = items;
    }

    public UserDto getUser() {
        return user;
    }

    public void setUser(UserDto user) {
        this.user = user;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}
