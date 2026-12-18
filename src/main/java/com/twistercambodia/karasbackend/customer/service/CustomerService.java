package com.twistercambodia.karasbackend.customer.service;

import com.twistercambodia.karasbackend.customer.dto.CustomerDto;
import com.twistercambodia.karasbackend.customer.entity.Customer;
import com.twistercambodia.karasbackend.customer.repository.CustomerRepository;
import com.twistercambodia.karasbackend.exception.exceptions.NotFoundException;
import com.twistercambodia.karasbackend.sale.entity.Sale;
import com.twistercambodia.karasbackend.sale.entity.SaleStatus;
import com.twistercambodia.karasbackend.sale.repository.SaleRepository;
import com.twistercambodia.karasbackend.sale.service.SaleBalance;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class CustomerService {
    private final CustomerRepository customerRepository;
    private final ModelMapper modelMapper;
    private final SaleRepository saleRepository;

    public CustomerService(CustomerRepository customerRepository, ModelMapper modelMapper, SaleRepository saleRepository) {
        this.customerRepository = customerRepository;
        this.modelMapper = modelMapper;
        this.saleRepository = saleRepository;
    }

    /** Fills in what each customer still owes across their held sales (cents). */
    public <T extends Iterable<CustomerDto>> T withOwed(T customers) {
        java.util.Map<String, CustomerDto> byId = new java.util.HashMap<>();
        for (CustomerDto c : customers) {
            c.setOwed(0L);
            if (c.getId() != null) byId.put(c.getId(), c);
        }
        if (byId.isEmpty()) return customers;
        for (Sale sale : saleRepository.findByCustomer_IdInAndStatus(byId.keySet(), SaleStatus.HOLD)) {
            CustomerDto c = byId.get(sale.getCustomer().getId());
            c.setOwed(c.getOwed() + SaleBalance.owed(sale));
        }
        return customers;
    }

    public CustomerDto withOwed(CustomerDto customer) {
        withOwed(List.of(customer));
        return customer;
    }

    public Page<Customer> findAll(String query, int page) {
        String q = query == null ? "" : query.trim();
        return this.customerRepository.findAll(q, PageRequest.of(page, 10));
    }

    public Customer findByIdOrThrowError(String id) throws RuntimeException {
        return this.customerRepository
                .findById(id)
                .orElseThrow(() -> new NotFoundException("Customer Not Found with ID=" + id));
    }

    public Customer create(CustomerDto customerDto) {
        customerDto.setId(null);
        Customer customer = this.convertToCustomer(customerDto);
        return this.customerRepository.save(customer);
    }

    public Customer update(String id, CustomerDto customerDto) throws RuntimeException {
        Customer customer = findByIdOrThrowError(id);

        customer.setName(customerDto.getName());
        customer.setNote(customerDto.getNote());
        customer.setAddress(customerDto.getAddress());
        customer.setContact(customerDto.getContact());

        return this.customerRepository.save(customer);
    }

    public Customer delete(String id) throws RuntimeException {
        Customer customer = this.findByIdOrThrowError(id);

        this.customerRepository.delete(customer);
        return customer;
    }

    public CustomerDto convertToCustomerDto(Customer customer) {
        return modelMapper.map(customer, CustomerDto.class);
    }

    public List<CustomerDto> convertToCustomerDto(List<Customer> customers) {
        return customers
                .stream()
                .map((customer) -> modelMapper.map(customer, CustomerDto.class))
                .collect(Collectors.toList());
    }

    public Customer convertToCustomer(CustomerDto customerDto) {
        return modelMapper.map(customerDto, Customer.class);
    }
}
