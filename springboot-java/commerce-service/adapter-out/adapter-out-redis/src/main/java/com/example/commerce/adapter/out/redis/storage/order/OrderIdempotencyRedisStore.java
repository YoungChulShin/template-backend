package com.example.commerce.adapter.out.redis.storage.order;

import com.example.commerce.application.domain.order.exception.OrderIdempotencyUnavailableException;
import com.example.commerce.application.port.out.order.OrderIdempotencyStore;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

@RequiredArgsConstructor
class OrderIdempotencyRedisStore implements OrderIdempotencyStore {
    private static final Logger log = LoggerFactory.getLogger(OrderIdempotencyRedisStore.class);

    private final StringRedisTemplate redis;
    private final Duration ttl;

    @Override
    public boolean store(long memberId, String idempotencyKey) {
        try {
            return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key(memberId, idempotencyKey), "", ttl));
        } catch (RuntimeException exception) {
            throw new OrderIdempotencyUnavailableException(exception);
        }
    }

    @Override
    public void remove(long memberId, String idempotencyKey) {
        try {
            redis.delete(key(memberId, idempotencyKey));
        } catch (RuntimeException exception) {
            log.atWarn().setCause(exception).log("주문 요청 키를 지우지 못했습니다. 보관 시간이 지나야 같은 키로 다시 주문할 수 있습니다.");
        }
    }

    private static String key(long memberId, String idempotencyKey) {
        return "commerce:order:idempotency:" + memberId + ":" + idempotencyKey;
    }
}
