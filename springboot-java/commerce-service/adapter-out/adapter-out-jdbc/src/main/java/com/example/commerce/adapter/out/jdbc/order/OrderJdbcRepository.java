package com.example.commerce.adapter.out.jdbc.order;

import com.example.commerce.application.domain.order.Order;
import org.springframework.data.repository.ListCrudRepository;

interface OrderJdbcRepository extends ListCrudRepository<Order, Long> {}
