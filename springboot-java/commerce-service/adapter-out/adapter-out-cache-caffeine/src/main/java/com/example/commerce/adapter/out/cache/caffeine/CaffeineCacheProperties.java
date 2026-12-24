package com.example.commerce.adapter.out.cache.caffeine;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;

/** 서버 메모리 캐시의 이름별 설정 */
@ConfigurationProperties("commerce.cache")
record CaffeineCacheProperties(Map<String, Spec> local) {
    CaffeineCacheProperties {
        Assert.notEmpty(local, "commerce.cache.local 설정은 필수입니다.");
    }

    record Spec(Duration ttl, long maxSize) {
        Spec {
            Assert.isTrue(ttl != null && ttl.isPositive(), "캐시 보관 시간(ttl)은 0보다 커야 합니다.");
            Assert.isTrue(maxSize > 0, "캐시 최대 개수(max-size)는 0보다 커야 합니다.");
        }
    }
}
