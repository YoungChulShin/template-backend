package com.example.commerce.application.port.in.order;

import com.example.commerce.application.domain.order.AdminOrderSearch;
import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderSummary;
import com.example.commerce.application.support.page.Slice;

/** 운영자의 주문 조회와 처리. 주문자와 관계없이 모든 주문을 다룬다. */
public interface AdminOrderManager {
    Order find(long orderId);

    /** 모든 회원의 주문을 최신순으로 반환한다. */
    Slice<OrderSummary> findAll(AdminOrderSearch search);

    /** 주문 완료 상태의 주문을 배송 중으로 바꾼다. */
    void ship(long orderId);

    /** 배송 중 상태의 주문을 배송 완료로 바꾼다. */
    void deliver(long orderId);
}
