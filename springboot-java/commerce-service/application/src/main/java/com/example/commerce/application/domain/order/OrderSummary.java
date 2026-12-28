package com.example.commerce.application.domain.order;

import com.example.commerce.application.domain.shared.Money;
import java.time.Instant;
import org.springframework.util.Assert;

/** 주문 목록 조회 모델. 주문항목 없이 총액만 담는다. */
public record OrderSummary(long orderId, long memberId, OrderStatus status, Money totalAmount, Instant orderedAt) {
    public OrderSummary {
        Assert.isTrue(orderId > 0, "주문 ID는 0보다 커야 합니다.");
        Assert.isTrue(memberId > 0, "주문자 ID는 0보다 커야 합니다.");
        Assert.notNull(status, "주문 상태는 필수입니다.");
        Assert.notNull(totalAmount, "주문 총액은 필수입니다.");
        Assert.notNull(orderedAt, "주문일시는 필수입니다.");
    }
}
