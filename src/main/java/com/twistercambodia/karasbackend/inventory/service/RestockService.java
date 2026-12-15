package com.twistercambodia.karasbackend.inventory.service;

import com.twistercambodia.karasbackend.auth.service.UserService;
import com.twistercambodia.karasbackend.exception.exceptions.BadRequestException;
import com.twistercambodia.karasbackend.exception.exceptions.ConflictException;
import com.twistercambodia.karasbackend.exception.exceptions.NotFoundException;
import com.twistercambodia.karasbackend.inventory.dto.RestockItemRequestDto;
import com.twistercambodia.karasbackend.inventory.dto.RestockRequestDto;
import com.twistercambodia.karasbackend.inventory.dto.RestockResponseDto;
import com.twistercambodia.karasbackend.inventory.entity.Restock;
import com.twistercambodia.karasbackend.inventory.entity.RestockItem;
import com.twistercambodia.karasbackend.inventory.enums.StockUpdate;
import com.twistercambodia.karasbackend.inventory.repository.RestockRepository;
import jakarta.transaction.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
public class RestockService {
    private final RestockRepository restockRepository;
    private final UserService userService;
    private final UnitService unitService;

    public RestockService(RestockRepository restockRepository, UserService userService, UnitService unitService) {
        this.restockRepository = restockRepository;
        this.userService = userService;
        this.unitService = unitService;
    }

    /** Newest first. */
    public Page<Restock> findAll(int page, int size) {
        return this.restockRepository.findAllByOrderByCreatedAtDescIdDesc(
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)))
        );
    }

    public Restock findByIdOrThrowError(String id) {
        return this.restockRepository
                .findById(id)
                .orElseThrow(() -> new NotFoundException("Restock Not Found with ID=" + id));
    }

    @Transactional(rollbackOn = Exception.class)
    public Restock create(RestockRequestDto dto, String userId) throws Exception {
        validate(dto);
        String requestId = dto.getRequestId() == null || dto.getRequestId().isBlank() ? null : dto.getRequestId();
        Optional<Restock> saved = findSaved(requestId, dto);
        if (saved.isPresent()) return saved.get();

        Restock restock = new Restock();
        restock.setUser(this.userService.findByIdOrThrowError(userId));
        restock.setNote(dto.getNote());
        restock.setRequestId(requestId);
        restock.setItems(new ArrayList<>());

        for (RestockItemRequestDto item : dto.getItems()) {
            RestockItem restockItem = new RestockItem();
            restockItem.setUnit(unitService.findByIdOrThrowError(item.getUnitId()));
            restockItem.setQuantity(item.getQuantity());
            restockItem.setStatus(item.getStatus());
            restockItem.setRestock(restock);
            restock.getItems().add(restockItem);
        }

        // the same request sent twice at once: the second waits here, then finds the first
        unitService.lockStock(restock.getItems().stream().map(RestockItem::getUnit).toList());
        saved = findSaved(requestId, dto);
        if (saved.isPresent()) return saved.get();

        unitService.batchStockUpdate(restock.getItems());

        return this.restockRepository.save(restock);
    }

    /** The restock this request already made, if any. Same id with other items is not a retry. */
    private Optional<Restock> findSaved(String requestId, RestockRequestDto dto) {
        if (requestId == null) return Optional.empty();
        Optional<Restock> saved = restockRepository.findByRequestId(requestId);
        if (saved.isPresent()) {
            List<String> before = saved.get().getItems().stream()
                    .map((i) -> i.getUnit().getId() + i.getStatus() + i.getQuantity()).sorted().toList();
            List<String> now = dto.getItems().stream()
                    .map((i) -> i.getUnitId() + i.getStatus() + i.getQuantity()).sorted().toList();
            if (!before.equals(now)) {
                throw new ConflictException("This restock was already saved with different items");
            }
        }
        return saved;
    }

    private void validate(RestockRequestDto dto) {
        if (dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new BadRequestException("A restock needs at least one item");
        }
        if (dto.getRequestId() != null && dto.getRequestId().length() > 64) {
            throw new BadRequestException("Invalid request id");
        }
        Set<String> units = new HashSet<>();
        for (RestockItemRequestDto item : dto.getItems()) {
            if (item.getStatus() == null || item.getStatus() == StockUpdate.SALE) {
                throw new BadRequestException("Each item must be RESTOCK, DEDUCT, LOST or COUNT");
            }
            boolean count = item.getStatus() == StockUpdate.COUNT;
            if (item.getQuantity() < 0 || (item.getQuantity() == 0 && !count)) {
                throw new BadRequestException("Quantity must be more than 0");
            }
            if (item.getUnitId() == null || !units.add(item.getUnitId())) {
                throw new BadRequestException("Each size can be listed once");
            }
        }
    }

    public RestockResponseDto convertToRestockResponseDto(Restock restock) {
        return new RestockResponseDto(restock, unitService::convertToUnitDto);
    }
}
