package com.example.commerce.application.domain.order.event;

import com.example.commerce.application.domain.shared.event.DomainEvent;
import java.time.Instant;

/** 주문이 취소되었다. */
public record OrderCanceled(long orderId, long memberId, Instant occurredAt) implements DomainEvent {
    /** 발생 시각을 받지 않으면 생성 시점을 발생 시각으로 쓴다. */
    public OrderCanceled(long orderId, long memberId) {
        this(orderId, memberId, Instant.now());
    }
}
