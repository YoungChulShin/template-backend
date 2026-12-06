package com.example.commerce.adapter.driven.jpa.product;

import com.example.commerce.application.port.driven.product.ProductRepository;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@AutoConfiguration(before = DataJpaRepositoriesAutoConfiguration.class)
@EntityScan(basePackageClasses = ProductJpaEntity.class)
@EnableJpaRepositories(basePackageClasses = ProductJpaRepository.class)
public class JpaAdapterConfiguration {
    @Bean
    ProductRepository productRepository(ProductJpaRepository repository) {
        return new ProductJpaAdapter(repository);
    }
}
