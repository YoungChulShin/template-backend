package com.example.commerce.application.domain.order;

public enum OrderStatus {
    /** 주문 완료 */
    ORDERED,
    /** 배송 중 */
    SHIPPING,
    /** 배송 완료 */
    DELIVERED,
    /** 취소 */
    CANCELED
}
