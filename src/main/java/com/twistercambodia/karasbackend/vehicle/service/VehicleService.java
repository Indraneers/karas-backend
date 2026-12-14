package com.twistercambodia.karasbackend.vehicle.service;

import com.twistercambodia.karasbackend.customer.entity.Customer;
import com.twistercambodia.karasbackend.customer.service.CustomerService;
import com.twistercambodia.karasbackend.exception.exceptions.NotFoundException;
import com.twistercambodia.karasbackend.vehicle.dto.VehicleDto;
import com.twistercambodia.karasbackend.vehicle.entity.Vehicle;
import com.twistercambodia.karasbackend.vehicle.repository.VehicleRepository;
import io.micrometer.common.util.StringUtils;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class VehicleService {
    private final VehicleRepository vehicleRepository;
    private final CustomerService customerService;
    private final ModelMapper modelMapper;

    public VehicleService(
            VehicleRepository vehicleRepository,
            CustomerService customerService,
            ModelMapper modelMapper) {
        this.vehicleRepository = vehicleRepository;
        this.customerService = customerService;
        this.modelMapper = modelMapper;
    }

    public Page<Vehicle> findAll(String query, int page) {
        String q = StringUtils.isBlank(query) ? "" : query.trim();
        return this.vehicleRepository.findAll(q, PageRequest.of(page, 10));
    }

    public Vehicle findByIdOrThrowException(String id) {
        return this.vehicleRepository
                .findById(id)
                .orElseThrow(() -> new NotFoundException("Vehicle Not Found with ID=" + id));
    }

    public List<Vehicle> findByCustomerId(String customerId) {
        return this.vehicleRepository.findByCustomerId(customerId);
    }

    public Vehicle create(VehicleDto vehicleDto) {
        vehicleDto.setId(null);
        Vehicle vehicle = convertToVehicle(vehicleDto);
        vehicle.setPlateNumber(normalizePlate(vehicleDto.getPlateNumber()));
        Customer customer = this.customerService.findByIdOrThrowError(vehicleDto.getCustomer().getId());
        vehicle.setCustomer(customer);
        return this.vehicleRepository.save(vehicle);
    }

    public Vehicle update(String id, VehicleDto vehicleDto) {
        Vehicle vehicle = this.findByIdOrThrowException(id);
        Customer customer = this.customerService.findByIdOrThrowError(vehicleDto.getCustomer().getId());

        vehicle.setVinNo(vehicleDto.getVinNo());
        vehicle.setEngineNo(vehicleDto.getEngineNo());
        vehicle.setMileage(vehicleDto.getMileage());
        vehicle.setNote(vehicleDto.getNote());
        vehicle.setPlateNumber(normalizePlate(vehicleDto.getPlateNumber()));
        vehicle.setMakeAndModel(vehicleDto.getMakeAndModel());
        vehicle.setCustomer(customer);
        vehicle.setVehicleType(vehicleDto.getVehicleType());
        vehicle.setUpdatedAt(Instant.now());

        return this.vehicleRepository.save(vehicle);
    }

    public Vehicle delete(String id) {
        Vehicle vehicle = this.findByIdOrThrowException(id);

        this.vehicleRepository.delete(vehicle);
        return vehicle;
    }

    public Vehicle convertToVehicle(VehicleDto vehicleDto) {
        return this.modelMapper.map(vehicleDto, Vehicle.class);
    }

    public VehicleDto convertToVehicleDto(Vehicle vehicle) {
        return this.modelMapper.map(vehicle, VehicleDto.class);
    }

    public List<VehicleDto> convertToVehicleDto(List<Vehicle> vehicles) {
        return vehicles
                .stream()
                .map((v) -> this.modelMapper.map(v, VehicleDto.class))
                .collect(Collectors.toList());
    }

    /** No plate is stored as null: the column is unique, and many walk-ins have none. */
    static String normalizePlate(String plate) {
        if (plate == null) return null;
        String p = plate.trim().toUpperCase();
        return p.isEmpty() || p.equals("-") ? null : p;
    }
}
