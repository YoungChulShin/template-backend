package com.example.commerce.adapter.out.jpa.order;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface OrderJpaRepository extends JpaRepository<OrderJpaEntity, Long> {
    @Override
    @EntityGraph(attributePaths = "items")
    Optional<OrderJpaEntity> findById(Long id);
}
