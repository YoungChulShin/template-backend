package com.example.commerce.adapter.out.redis.cache;

import java.util.Map;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;

/** 등록한 이름의 캐시만 만들고, 모든 캐시에 {@link FaultTolerantRedisCache}를 쓴다. */
class FaultTolerantRedisCacheManager extends RedisCacheManager {
    FaultTolerantRedisCacheManager(RedisCacheWriter writer, Map<String, RedisCacheConfiguration> caches) {
        super(writer, RedisCacheConfiguration.defaultCacheConfig(), false, caches);
    }

    @Override
    protected RedisCache createRedisCache(String name, RedisCacheConfiguration configuration) {
        return new FaultTolerantRedisCache(name, getCacheWriter(), configuration);
    }
}
