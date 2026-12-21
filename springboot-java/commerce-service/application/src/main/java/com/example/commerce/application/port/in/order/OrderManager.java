package com.example.commerce.application.port.in.order;

/** 운영자의 주문 처리 */
public interface OrderManager {
    /** 주문 완료 상태의 주문을 배송 중으로 바꾼다. */
    void ship(long orderId);

    /** 배송 중 상태의 주문을 배송 완료로 바꾼다. */
    void deliver(long orderId);
}
