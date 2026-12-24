package com.example.commerce.application.support.cache;

import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheResolver;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/** 캐시를 켠다. 저장 위치는 {@link CacheManagers}, 캐시 이름은 {@link CacheNames}에 정의하고, 저장 방식은 캐시 어댑터가 구현한다. */
@Configuration(proxyBeanMethods = false)
// 캐시에 값이 있으면 트랜잭션을 시작하지 않도록 트랜잭션보다 먼저 적용한다.
@EnableCaching(order = Ordered.LOWEST_PRECEDENCE - 1)
public class CacheConfiguration implements CachingConfigurer {
    /** 저장 위치를 빠뜨린 캐시가 엉뚱한 곳에 저장되지 않도록 기본 캐시를 두지 않는다. */
    @Override
    public CacheResolver cacheResolver() {
        return context -> {
            throw new IllegalStateException("캐시 애너테이션에 cacheManager를 지정해야 합니다: " + context.getMethod());
        };
    }
}
