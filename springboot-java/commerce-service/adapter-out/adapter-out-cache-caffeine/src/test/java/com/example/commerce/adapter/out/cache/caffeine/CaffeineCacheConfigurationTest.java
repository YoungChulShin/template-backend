package com.example.commerce.adapter.out.cache.caffeine;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.application.support.cache.CacheConfiguration;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;

@DisplayName("서버 메모리 캐시 설정")
class CaffeineCacheConfigurationTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CaffeineCacheConfiguration.class))
            .withPropertyValues("commerce.cache.local.member.ttl=7s", "commerce.cache.local.member.max-size=3");

    @Test
    @DisplayName("설정한 보관 시간과 최대 개수로 캐시를 만들고, 설정에 없는 캐시는 만들지 않는다")
    void createsConfiguredCachesOnly() {
        contextRunner.run(context -> {
            var cacheManager = context.getBean(CacheConfiguration.LOCAL, CacheManager.class);

            assertThat(cacheManager.getCache(CacheConfiguration.MEMBER))
                    .isInstanceOfSatisfying(CaffeineCache.class, cache -> {
                        var policy = cache.getNativeCache().policy();
                        assertThat(policy.expireAfterWrite().orElseThrow().getExpiresAfter())
                                .isEqualTo(Duration.ofSeconds(7));
                        assertThat(policy.eviction().orElseThrow().getMaximum()).isEqualTo(3);
                    });
            assertThat(cacheManager.getCache("unknown")).isNull();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"ttl=0s", "max-size=0"})
    @DisplayName("보관 시간이나 최대 개수가 0이면 서비스가 시작되지 않는다")
    void rejectsUnlimitedCache(String property) {
        contextRunner
                .withPropertyValues("commerce.cache.local.member." + property)
                .run(context -> assertThat(context).hasFailed());
    }
}
