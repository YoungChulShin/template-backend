package com.example.commerce.adapter.out.cache.caffeine;

import com.example.commerce.application.support.cache.CacheConfiguration;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@EnableConfigurationProperties(CaffeineCacheProperties.class)
public class CaffeineCacheConfiguration {
    /** 설정에 있는 캐시만 만든다. CaffeineCacheManager는 설정에 없는 이름을 쓰면 제한 없는 캐시를 새로 만든다. */
    @Bean(CacheConfiguration.LOCAL)
    CacheManager localCacheManager(CaffeineCacheProperties properties) {
        var caches = properties.local().entrySet().stream()
                .map(entry -> createCache(entry.getKey(), entry.getValue()))
                .toList();

        var cacheManager = new SimpleCacheManager();
        cacheManager.setCaches(caches);
        return cacheManager;
    }

    private static CaffeineCache createCache(String name, CaffeineCacheProperties.Spec spec) {
        var cache = Caffeine.newBuilder()
                .expireAfterWrite(spec.ttl())
                .maximumSize(spec.maxSize())
                .build();
        return new CaffeineCache(name, cache);
    }
}
