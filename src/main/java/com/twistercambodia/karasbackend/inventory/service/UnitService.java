package com.twistercambodia.karasbackend.inventory.service;

import com.twistercambodia.karasbackend.exception.exceptions.BadRequestException;
import com.twistercambodia.karasbackend.exception.exceptions.ConflictException;
import com.twistercambodia.karasbackend.exception.exceptions.NotFoundException;
import com.twistercambodia.karasbackend.inventory.dto.UnitRequestDto;
import com.twistercambodia.karasbackend.inventory.dto.UnitResponseDto;
import com.twistercambodia.karasbackend.inventory.entity.Product;
import com.twistercambodia.karasbackend.inventory.entity.RestockItem;
import com.twistercambodia.karasbackend.inventory.entity.Unit;
import com.twistercambodia.karasbackend.inventory.enums.StockUpdate;
import com.twistercambodia.karasbackend.inventory.exception.InvalidVariableUnit;
import com.twistercambodia.karasbackend.inventory.repository.UnitRepository;
import com.twistercambodia.karasbackend.sale.entity.Item;
import com.twistercambodia.karasbackend.storage.service.StorageService;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class UnitService {
    private final UnitRepository unitRepository;
    private final ProductService productService;
    private final ModelMapper modelMapper;
    private final StorageService storageService;
    private final EntityManager entityManager;

    public UnitService(
            UnitRepository unitRepository,
            ProductService productService,
            ModelMapper modelMapper,
            StorageService storageService,
            EntityManager entityManager) {
        this.unitRepository = unitRepository;
        this.productService = productService;
        this.modelMapper = modelMapper;
        this.storageService = storageService;
        this.entityManager = entityManager;
    }

    public Page<Unit> findAll(String query, String productId, int page) {
        return findAll(query, productId, null, null, page, 10);
    }

    /** POS grid: filter by category / subcategory too; size capped at 100. */
    public Page<Unit> findAll(String query, String productId, String subcategoryId, String categoryId, int page, int size) {
        return findAll(query, productId, subcategoryId, categoryId, page, size, false);
    }

    /** popular: best sellers of the last 90 days first. */
    public Page<Unit> findAll(String query, String productId, String subcategoryId, String categoryId, int page, int size, boolean popular) {
        String q = Objects.equals(query, "") ? null : query;
        String sub = Objects.equals(subcategoryId, "") ? null : subcategoryId;
        String cat = Objects.equals(categoryId, "") ? null : categoryId;
        int pageSize = Math.max(1, Math.min(size, 100));
        if (popular) {
            java.time.Instant since = java.time.Instant.now().minus(java.time.Duration.ofDays(90));
            return this.unitRepository.findAllPopular(q, productId, sub, cat, since, PageRequest.of(page, pageSize));
        }
        return this.unitRepository.findAll(q, productId, sub, cat, PageRequest.of(page, pageSize));
    }

    public List<Unit> fuzzySearch(String query, int limit) {
        if (query == null || query.trim().isEmpty()) {
            return List.of();
        }
        return this.unitRepository.fuzzySearch(query.trim(), Math.max(1, Math.min(limit, 50)));
    }

    public Unit findByIdOrThrowError(String id) throws RuntimeException {
        return this.unitRepository
                .findById(id)
                .orElseThrow(() -> new NotFoundException("Unit Not Found with ID=" + id));
    }

    @Transactional(rollbackOn = Exception.class)
    public Unit create(UnitRequestDto unitRequestDto, MultipartFile image) throws IOException {
        unitRequestDto.setId(null);
        Unit unit = this.convertToUnit(unitRequestDto);
        Product product = this.productService.findByIdOrThrowError(unitRequestDto.getProductId());

        boolean isInvalidToBaseUnit = unitRequestDto.getToBaseUnit() == 0;
        boolean invalidVariableUnit =
                product.isVariable()
                        && isInvalidToBaseUnit;

        if (invalidVariableUnit) {
            throw new InvalidVariableUnit();
        }

        if (isInvalidToBaseUnit) {
            throw new BadRequestException("Invalid to base unit field, it must be greater than 0");
        }

        // save unit first
        unit = this.unitRepository.save(unit);

        if (image != null) {
            String ext = storageService.getExtension(image.getOriginalFilename());
            unit.setImg(uploadUnitImg(unit.getId(), ext, image.getInputStream()));
            unit = this.unitRepository.save(unit);
        }

        return unit;
    }

    /**
     * Name, price, size and picture. Stock is never taken from here: the form only
     * knows the number it loaded, and sales may have been made since. Stock changes
     * through sales and restocks.
     */
    @Transactional(rollbackOn = Exception.class)
    public Unit update(String id, UnitRequestDto unitRequestDto, MultipartFile image) throws RuntimeException, IOException {
        Unit unit = findByIdOrThrowError(id);
        Product product = this.productService.findByIdOrThrowError(unitRequestDto.getProductId());

        boolean isInvalidToBaseUnit = unitRequestDto.getToBaseUnit() <= 0;
        boolean invalidVariableUnit =
                product.isVariable()
                        && isInvalidToBaseUnit;

        if (invalidVariableUnit) {
            throw new InvalidVariableUnit();
        }

        if (isInvalidToBaseUnit) {
            throw new BadRequestException("Invalid to base unit field, it must be greater than 0");
        }

        String img = unit.getImg();
        if (image != null) {
            String ext = storageService.getExtension(image.getOriginalFilename());
            String oldExt = storageService.getExtension(img);
            if (oldExt != null && !oldExt.isEmpty() && !ext.equals(oldExt)) {
                deleteUnitIcon(img);
            }
            img = uploadUnitImg(unit.getId(), ext, image.getInputStream());
        }

        lockStock(List.of(unit));
        resize(unit, unitRequestDto.getToBaseUnit());
        unit.setName(unitRequestDto.getName());
        unit.setPrice(unitRequestDto.getPrice());
        unit.setProduct(product);
        unit.setImg(img);
        unit.setUpdatedAt(Instant.now());

        return this.unitRepository.save(unit);
    }

    /**
     * Correcting a size (a drum saved as 1 becomes 208 L) keeps the number of packs:
     * 5 drums stay 5 drums, in stock and in history. Sales of variable products are
     * priced per litre, so their litres stay as they were and old totals don't move.
     */
    private void resize(Unit unit, long newSize) {
        long oldSize = unit.getToBaseUnit() > 0 ? unit.getToBaseUnit() : 1000;
        if (oldSize != newSize) {
            unit.setQuantity(Math.round((double) unit.getQuantity() * newSize / oldSize));
            unitRepository.rescaleRestocks(unit.getId(), oldSize, newSize);
            if (!unit.getProduct().isVariable()) {
                unitRepository.rescaleSales(unit.getId(), oldSize, newSize);
            }
        }
        unit.setToBaseUnit(newSize);
    }

    @Transactional
    public Unit delete(String id) throws RuntimeException {
        Unit unit = this.findByIdOrThrowError(id);
        if (unitRepository.countSales(id) > 0 || unitRepository.countRestocks(id) > 0) {
            throw new ConflictException("This size has sales or restocks, so it can't be deleted");
        }
        this.unitRepository.delete(unit);

        if (unit.getImg() != null && !unit.getImg().isEmpty()) {
            deleteUnitIcon(unit.getImg());
        }

        return unit;
    }

    public UnitResponseDto convertToUnitDto(Unit unit) {
        return signImages(new UnitResponseDto(unit));
    }

    /** Swaps stored picture paths for links the browser can open (an hour). */
    public UnitResponseDto signImages(UnitResponseDto unitDto) {
        if (unitDto == null) return null;
        if (unitDto.getImg() != null && !unitDto.getImg().isEmpty()) {
            unitDto.setImg(
                    storageService.generatePresignedUrl(
                            unitDto.getImg(),
                            Duration.ofHours(1)
                    )
            );
        }

        if (unitDto.getSubcategoryImg() != null && !unitDto.getSubcategoryImg().isEmpty()) {
            unitDto.setSubcategoryImg(
                    storageService.generatePresignedUrl(
                            unitDto.getSubcategoryImg(),
                            Duration.ofHours(1)
                    )
            );
        }

        return unitDto;
    }

    public List<UnitResponseDto> convertToUnitDto(List<Unit> units) {
        return units
                .stream()
                .map(this::convertToUnitDto)
                .collect(Collectors.toList());
    }

    public Unit convertToUnit(UnitRequestDto unitRequestDto) {
        return modelMapper.map(unitRequestDto, Unit.class);
    }

    public String getUnitImgUrl(String objectName, String ext) {
        return "/units/" + objectName + "." + ext;
    }

    public String uploadUnitImg(String id, String ext, InputStream inputStream) {
        String filename = getUnitImgUrl(id, ext);
        storageService.uploadFile(
                filename,
                inputStream
        );
        return filename;
    }

    /**
     * Call before changing stock: holds the rows so another till waits its turn, and
     * rereads them so the change lands on the current number. Needs a transaction.
     */
    public void lockStock(Collection<Unit> units) {
        List<String> ids = units.stream().map(Unit::getId).distinct().sorted().toList();
        if (ids.isEmpty()) return;
        entityManager.flush();
        unitRepository.lockByIds(ids);
        ids.forEach((id) -> entityManager.refresh(entityManager.find(Unit.class, id)));
    }

    public void batchStockUpdate(List<Item> items, StockUpdate stockUpdate) {
        lockStock(items.stream().map(Item::getStockSource).toList());
        items.forEach((i) -> stockUpdate(i.getStockSource(), i.getQuantity(), stockUpdate));
    }

    public void batchStockUpdate(List<RestockItem> restockItems) {
        lockStock(restockItems.stream().map(RestockItem::getUnit).toList());
        for (RestockItem i : restockItems) {
            i.setStockBefore(i.getUnit().getQuantity());
            stockUpdate(i.getUnit(), i.getQuantity(), i.getStatus());
        }
    }

    private void stockUpdate(Unit unit, int quantity, StockUpdate stockUpdate) {
        unit.setQuantity(switch (stockUpdate) {
            case RESTOCK -> unit.getQuantity() + quantity;
            case COUNT -> quantity;
            case SALE, DEDUCT, LOST -> unit.getQuantity() - quantity;
        });
    }

    public void deleteUnitIcon(String filename) {
        storageService.deleteFile(
                filename
        );
    }
}
