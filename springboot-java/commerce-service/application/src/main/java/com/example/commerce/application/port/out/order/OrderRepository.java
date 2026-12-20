package com.example.commerce.application.port.out.order;

import com.example.commerce.application.domain.order.Order;
import java.util.Optional;

/** 주문 저장 및 조회 */
public interface OrderRepository {
    Order save(Order order);

    Optional<Order> findById(long id);
}
