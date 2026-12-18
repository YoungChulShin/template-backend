package com.example.commerce.adapter.out.jdbc.order;

import com.example.commerce.application.port.out.order.OrderRepository;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.data.jdbc.autoconfigure.DataJdbcRepositoriesAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;

@AutoConfiguration(before = DataJdbcRepositoriesAutoConfiguration.class)
@EnableJdbcRepositories(basePackageClasses = OrderJdbcRepository.class)
public class OrderJdbcConfiguration {
    @Bean
    OrderRepository orderRepository(OrderJdbcRepository repository) {
        return new OrderJdbcAdapter(repository);
    }
}
