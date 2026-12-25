package com.example.commerce.adapter.out.redis.storage.order;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;

@ConfigurationProperties("commerce.order.idempotency")
record OrderIdempotencyProperties(Duration ttl) {
    OrderIdempotencyProperties {
        Assert.isTrue(ttl != null && ttl.isPositive(), "주문 요청 키의 보관 시간(ttl)은 0보다 커야 합니다.");
    }
}
