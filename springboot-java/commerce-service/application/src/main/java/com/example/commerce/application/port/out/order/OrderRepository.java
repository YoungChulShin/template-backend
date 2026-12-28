package com.example.commerce.application.port.out.order;

import com.example.commerce.application.domain.order.AdminOrderSearch;
import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderSearch;
import com.example.commerce.application.domain.order.OrderSummary;
import com.example.commerce.application.domain.order.exception.OrderConcurrentModificationException;
import com.example.commerce.application.support.page.Page;
import com.example.commerce.application.support.page.Slice;
import java.util.Optional;

/** 주문 저장 및 조회 */
public interface OrderRepository {
    Order save(Order order);

    Optional<Order> findById(long id);

    /**
     * 저장된 주문의 변경을 저장한다. 주문항목은 주문과 함께 생성된 뒤 바뀌지 않으므로 다시 저장하지 않는다.
     *
     * @throws OrderConcurrentModificationException 조회한 이후 다른 요청이 주문을 먼저 변경한 경우
     */
    void update(Order order);

    /** 주문자의 주문 요약을 최신순(ID 내림차순)으로 반환한다. */
    Page<OrderSummary> findAll(long memberId, OrderSearch search);

    /** 모든 회원의 주문 요약을 최신순(ID 내림차순)으로 반환한다. */
    Slice<OrderSummary> findAll(AdminOrderSearch search);
}
