package com.example.commerce.application.support.cache;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/** 캐시를 켜고 저장 위치와 캐시 이름을 정의한다. 저장 방식은 캐시 어댑터가 구현한다. */
@Configuration(proxyBeanMethods = false)
@EnableCaching
public class CacheConfiguration {
    /** 서버마다 메모리에 따로 저장한다. 값이 바뀌어도 다른 서버에는 보관 시간이 지나야 반영된다. */
    public static final String LOCAL = "localCacheManager";

    /** 회원 서비스에서 조회한 회원 */
    public static final String MEMBER = "member";
}
