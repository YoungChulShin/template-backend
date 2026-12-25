package com.example.commerce.adapter.out.redis.storage.order;

import com.example.commerce.application.port.out.order.OrderIdempotencyStore;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;

@AutoConfiguration(after = DataRedisAutoConfiguration.class)
@EnableConfigurationProperties(OrderIdempotencyProperties.class)
public class OrderRedisConfiguration {
    @Bean
    OrderIdempotencyStore orderIdempotencyStore(StringRedisTemplate redis, OrderIdempotencyProperties properties) {
        return new OrderIdempotencyRedisStore(redis, properties.ttl());
    }
}
