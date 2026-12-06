package com.example.commerce.adapter.driven.redis.product;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.json.JsonMapper;

@AutoConfiguration
@ConditionalOnProperty(prefix = "commerce.cache.products", name = "enabled", havingValue = "true")
public class RedisProductCacheConfiguration {
    @Bean
    RedisProductListCache productListCache(StringRedisTemplate redis, JsonMapper mapper) {
        return new RedisProductListCache(redis, mapper);
    }
}
