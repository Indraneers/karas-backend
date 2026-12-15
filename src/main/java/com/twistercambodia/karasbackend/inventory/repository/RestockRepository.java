package com.twistercambodia.karasbackend.inventory.repository;

import com.twistercambodia.karasbackend.inventory.entity.Restock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.CrudRepository;

import java.util.Optional;

public interface RestockRepository extends CrudRepository<Restock, String> {
    Page<Restock> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    Optional<Restock> findByRequestId(String requestId);
}
