package com.example.commerce.adapter.out.redis.storage.order;

import com.example.commerce.application.domain.order.exception.OrderIdempotencyUnavailableException;
import com.example.commerce.application.port.out.order.OrderIdempotencyStore;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.ReturnType;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

@RequiredArgsConstructor
class OrderIdempotencyRedisStore implements OrderIdempotencyStore {
    private static final Logger log = LoggerFactory.getLogger(OrderIdempotencyRedisStore.class);

    /** 확인과 삭제 사이에 다른 요청이 저장한 키를 지우지 않도록 한 번에 실행한다. */
    private static final byte[] REMOVE_IF_OWNED =
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) end return 0"
                    .getBytes(StandardCharsets.UTF_8);

    private final StringRedisTemplate redis;
    private final Duration ttl;

    @Override
    public boolean store(long memberId, String idempotencyKey) {
        var key = key(memberId, idempotencyKey);
        var owner = UUID.randomUUID().toString();
        try {
            // 연결이 끊겨 클라이언트가 명령을 다시 보냈다면, 이미 있는 키가 이 요청의 것일 수 있다.
            return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, owner, ttl))
                    || owner.equals(redis.opsForValue().get(key));
        } catch (RuntimeException exception) {
            removeIfOwned(key, owner);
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

    /** 응답을 받지 못했어도 저장됐을 수 있다. 남겨 두면 주문하지 않았는데도 중복 요청으로 거절한다. */
    private void removeIfOwned(String key, String owner) {
        try {
            // RedisScript는 응답을 받은 뒤 스크립트를 다시 보내기도 해서, Redis가 늦으면 실행되지 않을 수 있다.
            redis.execute((RedisCallback<Long>) connection -> connection
                    .scriptingCommands()
                    .eval(
                            REMOVE_IF_OWNED,
                            ReturnType.INTEGER,
                            1,
                            key.getBytes(StandardCharsets.UTF_8),
                            owner.getBytes(StandardCharsets.UTF_8)));
        } catch (RuntimeException exception) {
            log.atWarn().setCause(exception).log("저장 결과를 알 수 없는 주문 요청 키를 지우지 못했습니다. 보관 시간이 지나야 같은 키로 다시 주문할 수 있습니다.");
        }
    }

    private static String key(long memberId, String idempotencyKey) {
        return "commerce:order:idempotency:" + memberId + ":" + idempotencyKey;
    }
}
