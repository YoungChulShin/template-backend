package com.example.commerce.adapter.out.redis.cache;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;

/** 공용 캐시의 이름별 설정 */
@ConfigurationProperties("commerce.cache")
record SharedCacheProperties(Map<String, Spec> shared) {
    SharedCacheProperties {
        Assert.notEmpty(shared, "commerce.cache.shared 설정은 필수입니다.");
    }

    Duration ttl(String name) {
        var spec = shared.get(name);
        Assert.notNull(spec, () -> "commerce.cache.shared." + name + " 설정은 필수입니다.");

        return spec.ttl();
    }

    record Spec(Duration ttl) {
        Spec {
            Assert.isTrue(ttl != null && ttl.isPositive(), "캐시 보관 시간(ttl)은 0보다 커야 합니다.");
        }
    }
}
