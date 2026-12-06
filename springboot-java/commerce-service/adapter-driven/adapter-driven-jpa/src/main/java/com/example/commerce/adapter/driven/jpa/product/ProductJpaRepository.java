package com.example.commerce.adapter.driven.jpa.product;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface ProductJpaRepository extends JpaRepository<ProductJpaEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ProductJpaEntity> findForUpdateById(long id);

    Page<ProductJpaEntity> findAllBySaleStatus(String saleStatus, Pageable pageable);
}
