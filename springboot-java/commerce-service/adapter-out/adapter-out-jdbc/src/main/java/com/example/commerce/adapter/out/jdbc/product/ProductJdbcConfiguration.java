package com.example.commerce.adapter.out.jdbc.product;

import com.example.commerce.application.port.out.product.ProductRepository;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.data.jdbc.autoconfigure.DataJdbcRepositoriesAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;

@AutoConfiguration(before = DataJdbcRepositoriesAutoConfiguration.class)
@EnableJdbcRepositories(basePackageClasses = ProductJdbcRepository.class)
public class ProductJdbcConfiguration {
    @Bean
    ProductRepository productRepository(ProductJdbcRepository repository) {
        return new ProductJdbcAdapter(repository);
    }
}
