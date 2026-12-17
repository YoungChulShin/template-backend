package com.example.commerce.application.domain.shared.event;

import java.time.Instant;

/** 도메인에서 발생한 업무 사실 */
public interface DomainEvent {
    Instant occurredAt();
}
