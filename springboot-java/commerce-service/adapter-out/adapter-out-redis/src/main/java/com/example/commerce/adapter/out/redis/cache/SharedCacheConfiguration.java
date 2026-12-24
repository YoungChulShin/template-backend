package com.example.commerce.adapter.out.redis.cache;

import com.example.commerce.application.domain.product.ProductDetail;
import com.example.commerce.application.domain.shared.Money;
import com.example.commerce.application.support.cache.CacheManagers;
import com.example.commerce.application.support.cache.CacheNames;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import tools.jackson.databind.json.JsonMapper;

/** Redis에 JSON으로 저장하는 공용 캐시. 캐시를 추가할 때는 이름과 저장할 타입을 여기에 등록한다. */
@AutoConfiguration(after = DataRedisAutoConfiguration.class)
@EnableConfigurationProperties(SharedCacheProperties.class)
public class SharedCacheConfiguration {
    private static final JsonMapper JSON_MAPPER =
            JsonMapper.builder().addMixIn(Money.class, MoneyJson.class).build();

    @Bean(CacheManagers.SHARED)
    CacheManager sharedCacheManager(RedisConnectionFactory connectionFactory, SharedCacheProperties properties) {
        // 기본값은 결과를 기다리지 않아, 상품을 바꾼 직후 이전 값이 보이거나 실패를 알 수 없다.
        var writer = RedisCacheWriter.create(
                connectionFactory, RedisCacheWriter.RedisCacheWriterConfigurer::immediateWrites);
        var caches =
                Map.of(CacheNames.PRODUCT_DETAIL, cache(CacheNames.PRODUCT_DETAIL, ProductDetail.class, properties));

        var cacheManager = new FaultTolerantRedisCacheManager(writer, caches);
        cacheManager.setTransactionAware(true);
        return cacheManager;
    }

    private static RedisCacheConfiguration cache(String name, Class<?> type, SharedCacheProperties properties) {
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(properties.ttl(name))
                .computePrefixWith(cacheName -> "commerce:cache:" + cacheName + ":")
                .disableCachingNullValues()
                .serializeValuesWith(
                        SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(JSON_MAPPER, type)));
    }

    /** 금액을 숫자 하나로 저장한다. */
    private abstract static class MoneyJson {
        @JsonValue
        abstract BigDecimal getAmount();

        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static Money of(BigDecimal amount) {
            throw new UnsupportedOperationException();
        }
    }
}
