package com.example.commerce.application.port.out.order;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderSearch;
import com.example.commerce.application.domain.order.OrderSummary;
import com.example.commerce.application.support.page.Page;
import java.util.Optional;

/** 주문 저장 및 조회 */
public interface OrderRepository {
    Order save(Order order);

    Optional<Order> findById(long id);

    /** 주문자의 주문 요약을 최신순(ID 내림차순)으로 반환한다. */
    Page<OrderSummary> findAll(OrderSearch search);
}
