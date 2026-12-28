package com.example.commerce.application.domain.order;

import java.util.Optional;
import org.springframework.util.Assert;

/** 운영자의 주문 목록 조회 조건. lastOrderId는 마지막으로 본 주문이며, 그보다 먼저 받은 주문부터 조회한다. 없으면 최신 주문부터 조회한다. */
public record AdminOrderSearch(Optional<OrderStatus> status, Optional<Long> lastOrderId, int size) {
    public static final int MAX_SIZE = 100;

    public AdminOrderSearch {
        Assert.notNull(status, "주문 상태 필터는 Optional로 전달해야 합니다.");
        Assert.notNull(lastOrderId, "마지막 주문 ID는 Optional로 전달해야 합니다.");
        Assert.isTrue(lastOrderId.orElse(1L) > 0, "마지막 주문 ID는 0보다 커야 합니다.");
        Assert.isTrue(size >= 1 && size <= MAX_SIZE, "주문 목록 조회 개수는 1 이상 100 이하여야 합니다.");
    }
}
