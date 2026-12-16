package com.example.commerce.bootstrap.api;

import com.example.commerce.application.service.product.ProductManagerService;
import com.example.commerce.application.service.product.ProductQueryService;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import({ProductManagerService.class, ProductQueryService.class})
public class CommerceApplication {
    public static void main(String[] args) {
        SpringApplication.run(CommerceApplication.class, args);
    }
}
