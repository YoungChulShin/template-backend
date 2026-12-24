package com.example.commerce.adapter.out.redis.cache;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheWriter;

/**
 * Redis 오류를 로그로만 남긴다. 읽지 못하면 캐시에 값이 없는 것으로 본다.
 *
 * <p>커밋 후에 지우다 실패하면 CacheErrorHandler를 거치지 않아 이미 커밋된 요청이 오류로 응답하므로 캐시에서 직접 처리한다.
 */
class FaultTolerantRedisCache extends RedisCache {
    private static final Logger log = LoggerFactory.getLogger(FaultTolerantRedisCache.class);

    FaultTolerantRedisCache(String name, RedisCacheWriter writer, RedisCacheConfiguration configuration) {
        super(name, writer, configuration);
    }

    @Override
    protected Object lookup(Object key) {
        try {
            return super.lookup(key);
        } catch (RuntimeException exception) {
            warn("캐시를 읽지 못해 원본에서 조회합니다.", key, exception);
            return null;
        }
    }

    @Override
    public void put(Object key, Object value) {
        try {
            super.put(key, value);
        } catch (RuntimeException exception) {
            warn("캐시에 저장하지 못했습니다.", key, exception);
        }
    }

    @Override
    public void evict(Object key) {
        try {
            super.evict(key);
        } catch (RuntimeException exception) {
            warn("캐시를 지우지 못했습니다. 보관 시간이 지날 때까지 이전 값이 보일 수 있습니다.", key, exception);
        }
    }

    private void warn(String message, Object key, RuntimeException exception) {
        log.atWarn()
                .addKeyValue("cache_name", getName())
                .addKeyValue("cache_key", key)
                .addKeyValue("cause", exception.toString())
                .log(message);
    }
}
