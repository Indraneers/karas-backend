package com.twistercambodia.karasbackend.sale.service;

import com.twistercambodia.karasbackend.auth.entity.User;
import com.twistercambodia.karasbackend.auth.service.UserService;
import com.twistercambodia.karasbackend.customer.entity.Customer;
import com.twistercambodia.karasbackend.customer.service.CustomerService;
import com.twistercambodia.karasbackend.exception.exceptions.NotFoundException;
import com.twistercambodia.karasbackend.inventory.entity.Unit;
import com.twistercambodia.karasbackend.inventory.enums.StockUpdate;
import com.twistercambodia.karasbackend.inventory.service.UnitService;
import com.twistercambodia.karasbackend.maintenance.entity.Maintenance;
import com.twistercambodia.karasbackend.maintenance.service.MaintenanceService;
import com.twistercambodia.karasbackend.sale.dto.ItemRequestDto;
import com.twistercambodia.karasbackend.sale.dto.SaleFilter;
import com.twistercambodia.karasbackend.sale.dto.SaleRequestDto;
import com.twistercambodia.karasbackend.sale.dto.SaleResponseDto;
import com.twistercambodia.karasbackend.sale.entity.Item;
import com.twistercambodia.karasbackend.sale.entity.Sale;
import com.twistercambodia.karasbackend.sale.entity.SaleStatus;
import com.twistercambodia.karasbackend.exception.exceptions.BadRequestException;
import com.twistercambodia.karasbackend.sale.repository.SaleRepository;
import com.twistercambodia.karasbackend.sale.specification.SaleSpecification;
import com.twistercambodia.karasbackend.vehicle.entity.Vehicle;
import com.twistercambodia.karasbackend.vehicle.service.VehicleService;
import jakarta.transaction.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SaleService {
    private final SaleRepository saleRepository;
    private final UserService userService;
    private final CustomerService customerService;
    private final VehicleService vehicleService;
    private final UnitService unitService;
    private final MaintenanceService maintenanceService;

    public SaleService(
            SaleRepository saleRepository,
            UserService userService,
            CustomerService customerService,
            VehicleService vehicleService,
            UnitService unitService,
            MaintenanceService maintenanceService
    ) {
        this.saleRepository = saleRepository;
        this.userService = userService;
        this.customerService = customerService;
        this.vehicleService = vehicleService;
        this.unitService = unitService;
        this.maintenanceService = maintenanceService;
    }

    public Page<Sale> findAll(SaleFilter saleFilter, int page) {
        return findAll(saleFilter, page, 10);
    }

    /** Newest by sale date (a back-dated receipt sorts where it happened), then by id. */
    public Page<Sale> findAll(SaleFilter saleFilter, int page, int size) {
        Specification<Sale> saleSpecification = SaleSpecification.filterBy(saleFilter);
        int pageSize = Math.max(1, Math.min(size, 100));
        return this.saleRepository.findAll(
                saleSpecification,
                PageRequest.of(page, pageSize, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")))
        );
    }

    public Sale findByIdOrThrowException(String id) throws Exception {
        return this.saleRepository.findById(extractNumber(id)).orElseThrow(
                () -> new NotFoundException("Sale not found with ID={}" + id)
        );
    }

    @Transactional
    public Sale create(SaleRequestDto saleRequestDto) throws Exception {
        // a retried request (lost response, double tap) gets the sale it already made
        String requestId = saleRequestDto.getRequestId();
        if (requestId != null && !requestId.isBlank()) {
            java.util.Optional<Sale> existing = this.saleRepository.findByRequestId(requestId);
            if (existing.isPresent()) return existing.get();
        }
        Sale sale = new Sale();
        sale.setDiscount(saleRequestDto.getDiscount());
        sale.setStatus(saleRequestDto.getStatus());
        sale.setPaymentType(saleRequestDto.getPaymentType());

        User user = this.userService.findByIdOrThrowError(saleRequestDto.getUserId());
        Customer customer = this.customerService.findByIdOrThrowError(saleRequestDto.getCustomerId());
        Vehicle vehicle = this.vehicleService.findByIdOrThrowException(saleRequestDto.getVehicleId());

        sale.setDueAt(Instant.parse(saleRequestDto.getDueAt()));
        sale.setUser(user);
        sale.setCustomer(customer);
        sale.setVehicle(vehicle);
        sale.setCreatedAt(issuedAt(saleRequestDto, Instant.now()));
        if (requestId != null && !requestId.isBlank()) sale.setRequestId(requestId);
        applyMileageAndPayment(sale, vehicle, saleRequestDto);

        List<Item> items = new ArrayList<>();

        for (ItemRequestDto itemRequestDto : saleRequestDto.getItems()) {
            items.add(toItem(itemRequestDto, sale, Set.of()));
        }

        sale.setItems(items);


        Sale saleResult = this.saleRepository.save(sale);

        unitService.batchStockUpdate(saleResult.getItems(), StockUpdate.SALE);

        if (saleRequestDto.getMaintenance() != null) {
            saleRequestDto.getMaintenance().setSaleId(saleResult.getId());
            Maintenance maintenance = this.maintenanceService.create(saleRequestDto.getMaintenance());
            saleResult.setMaintenance(maintenance);
        }

        return saleResult;
    }

    @Transactional
    public Sale update(String id, SaleRequestDto saleRequestDto) throws Exception {
        Sale sale = this.findByIdOrThrowException(id);

        User user = this.userService.findByIdOrThrowError(saleRequestDto.getUserId());
        Customer customer = this.customerService.findByIdOrThrowError(saleRequestDto.getCustomerId());
        Vehicle vehicle = this.vehicleService.findByIdOrThrowException(saleRequestDto.getVehicleId());

        sale.setDueAt(Instant.parse(saleRequestDto.getDueAt()));
        sale.setUser(user);
        sale.setCustomer(customer);
        sale.setVehicle(vehicle);
        sale.setDiscount(saleRequestDto.getDiscount());
        sale.setStatus(saleRequestDto.getStatus());
        sale.setPaymentType(saleRequestDto.getPaymentType());
        sale.setCreatedAt(issuedAt(saleRequestDto, sale.getCreatedAt()));
        applyMileageAndPayment(sale, vehicle, saleRequestDto);

        // a choice already on this sale stays valid even if sizes were edited since
        Set<String> oldSources = sale.getItems().stream()
                .filter((i) -> i.getStockUnit() != null)
                .map((i) -> i.getUnit().getId() + i.getStockUnit().getId())
                .collect(Collectors.toSet());

        lockAllStock(sale.getItems(), saleRequestDto.getItems());
        unitService.batchStockUpdate(sale.getItems(), StockUpdate.RESTOCK);

        sale.getItems().clear();

        List<Item> items = new ArrayList<>();

        for (ItemRequestDto itemRequestDto : saleRequestDto.getItems()) {
            items.add(toItem(itemRequestDto, sale, oldSources));
        }

        sale.getItems().addAll(items);

        // the last service was removed in the edit: drop the maintenance (orphanRemoval deletes it)
        if (saleRequestDto.getMaintenance() == null && sale.getMaintenance() != null) {
            sale.setMaintenance(null);
        }

        Sale saleResult = this.saleRepository.save(sale);

        if (saleRequestDto.getMaintenance() != null) {
            Maintenance maintenance;
            saleRequestDto.getMaintenance().setVehicleId(vehicle.getId());
            if (sale.getMaintenance() != null) {
                sale.getMaintenance().setVehicle(vehicle);
                maintenance = this.maintenanceService.update(
                        sale.getMaintenance().getId(),
                        saleRequestDto.getMaintenance()
                );
            } else {
                saleRequestDto.getMaintenance().setSaleId(saleResult.getId());
                maintenance = this.maintenanceService.create(saleRequestDto.getMaintenance());
            }
            sale.setMaintenance(maintenance);
        }

        unitService.batchStockUpdate(saleResult.getItems(), StockUpdate.SALE);

        return saleResult;
    }

    @Transactional
    public Sale delete(String id) throws Exception {
        Sale sale = this.findByIdOrThrowException(id);
        // soft: the stock goes back on the shelf, the row and its number stay for a restore
        unitService.batchStockUpdate(sale.getItems(), StockUpdate.RESTOCK);
        sale.setDeletedAt(Instant.now());
        return this.saleRepository.save(sale);
    }

    public Page<Sale> findDeleted(String q, int page, int size) {
        String text = q == null ? "" : q.trim();
        String plain = text.replaceAll("[^a-zA-Z0-9]", "");
        String digits = text.replaceAll("\\D", "");
        long num = digits.isEmpty() || digits.length() > 12 ? -1 : Long.parseLong(digits);
        return this.saleRepository.findDeleted(
                "%" + text + "%",
                plain.isEmpty() ? "" : "%" + plain + "%",
                num,
                PageRequest.of(page, Math.max(1, Math.min(size, 100)))
        );
    }

    /** Back under the same number; its stock is taken off the shelf again. */
    @Transactional
    public Sale restore(String id) {
        Sale sale = this.saleRepository.findDeletedById(extractNumber(id)).orElseThrow(
                () -> new NotFoundException("No deleted sale with ID=" + id)
        );
        lockAllStock(sale.getItems(), List.of());
        unitService.batchStockUpdate(sale.getItems(), StockUpdate.SALE);
        sale.setDeletedAt(null);
        return this.saleRepository.save(sale);
    }

    public List<SaleResponseDto> convertToSaleResponseDto(List<Sale> sales) {
        return sales
                .stream()
                .map(this::convertToSaleResponseDto)
                .collect(Collectors.toList());
    }

    public SaleResponseDto convertToSaleResponseDto(Sale sale) {
        SaleResponseDto dto = new SaleResponseDto(sale);
        // sale lines show the product picture too, so their paths need signing like the catalogue's
        if (dto.getItems() != null) {
            dto.getItems().forEach((i) -> {
                unitService.signImages(i.getUnit());
                unitService.signImages(i.getStockUnit());
            });
        }
        return dto;
    }

    /**
     * Mileage is the odometer at this visit; it also moves the vehicle's
     * current mileage forward (never backward, so editing an old sale
     * can't rewind it). Paid amount only means something while on HOLD.
     */
    /** The requested issue time, or the fallback when none was sent. Never in the future. */
    private Instant issuedAt(SaleRequestDto dto, Instant fallback) {
        String raw = dto.getCreatedAt();
        if (raw == null || raw.isBlank()) return fallback;
        Instant at;
        try {
            at = Instant.parse(raw);
        } catch (Exception e) {
            throw new BadRequestException("Invalid sale date");
        }
        if (at.isAfter(Instant.now().plusSeconds(300))) {
            throw new BadRequestException("Sale date cannot be in the future");
        }
        return at;
    }

    private void applyMileageAndPayment(Sale sale, Vehicle vehicle, SaleRequestDto dto) {
        Integer mileage = dto.getMileage();
        if (mileage != null && mileage < 0) {
            throw new BadRequestException("Mileage cannot be negative");
        }
        sale.setMileage(mileage);
        // The vehicle's km is the reading on its newest sale that has one, so a
        // typo is fixed by editing that sale (no upward-only ratchet). Editing an
        // older sale leaves the current km alone.
        Long selfId = sale.getId() == null ? -1L : sale.getId();
        var newestOther = saleRepository
                .findFirstByVehicleIdAndMileageIsNotNullAndIdNotOrderByCreatedAtDesc(vehicle.getId(), selfId);
        boolean isNewest = newestOther.isEmpty()
                || sale.getCreatedAt() == null
                || sale.getCreatedAt().isAfter(newestOther.get().getCreatedAt());
        if (isNewest) {
            if (mileage != null) {
                vehicle.setMileage(mileage);
            } else if (newestOther.isPresent()) {
                vehicle.setMileage(newestOther.get().getMileage());
            }
        }
        if (dto.getPaidAmount() < 0) {
            throw new BadRequestException("Paid amount cannot be negative");
        }
        sale.setPaidAmount(dto.getStatus() == SaleStatus.HOLD ? dto.getPaidAmount() : 0);
    }

    private Item toItem(ItemRequestDto dto, Sale sale, Set<String> knownSources) {
        Item item = new Item();
        item.setPrice(dto.getPrice());
        item.setDiscount(dto.getDiscount());
        item.setQuantity(dto.getQuantity());
        item.setUnit(this.unitService.findByIdOrThrowError(dto.getUnitId()));
        item.setSale(sale);

        String sourceId = dto.getStockUnitId();
        if (sourceId != null && !sourceId.isBlank() && !sourceId.equals(dto.getUnitId())) {
            Unit unit = item.getUnit();
            Unit source = this.unitService.findByIdOrThrowError(sourceId);
            // Stock is counted in the base unit (litres), so a drum saved as size 1 would
            // lose a whole drum per litre. Only a bigger size of the same product counts.
            boolean fits = source.getProduct().getId().equals(unit.getProduct().getId())
                    && source.getToBaseUnit() > unit.getToBaseUnit();
            if (!fits && !knownSources.contains(unit.getId() + source.getId())) {
                throw new BadRequestException("Stock can only come from a bigger size of the same product");
            }
            item.setStockUnit(source);
        }
        return item;
    }

    /** Old and new lines in one go, so two edits at once can't wait on each other forever. */
    private void lockAllStock(List<Item> before, List<ItemRequestDto> after) {
        List<Unit> units = new ArrayList<>(before.stream().map(Item::getStockSource).toList());
        for (ItemRequestDto dto : after) {
            String id = dto.getStockUnitId() == null || dto.getStockUnitId().isBlank() ? dto.getUnitId() : dto.getStockUnitId();
            units.add(this.unitService.findByIdOrThrowError(id));
        }
        this.unitService.lockStock(units);
    }

    public static Long extractNumber(String formattedId) {
        if (formattedId == null || !formattedId.startsWith("GR-") || formattedId.length() != 11) {
            throw new BadRequestException("Invalid GR ID format: " + formattedId);
        }
        // Extract the numeric part (8 digits after "GR-")
        return Long.parseLong(formattedId.substring(3));
    }

}
