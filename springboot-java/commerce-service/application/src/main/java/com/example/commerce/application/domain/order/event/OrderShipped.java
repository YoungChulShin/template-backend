package com.example.commerce.application.domain.order.event;

import com.example.commerce.application.domain.shared.event.DomainEvent;
import java.time.Instant;

/** 주문이 발송되었다. */
public record OrderShipped(long orderId, long memberId, Instant occurredAt) implements DomainEvent {}
