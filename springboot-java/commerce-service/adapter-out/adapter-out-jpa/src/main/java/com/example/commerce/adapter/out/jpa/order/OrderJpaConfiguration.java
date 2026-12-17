package com.example.commerce.adapter.out.jpa.order;

import com.example.commerce.application.port.out.order.OrderRepository;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@AutoConfiguration(before = DataJpaRepositoriesAutoConfiguration.class)
@EntityScan(basePackageClasses = OrderJpaEntity.class)
@EnableJpaRepositories(basePackageClasses = OrderJpaRepository.class)
public class OrderJpaConfiguration {
    @Bean
    OrderRepository orderRepository(OrderJpaRepository repository) {
        return new OrderJpaAdapter(repository);
    }
}
