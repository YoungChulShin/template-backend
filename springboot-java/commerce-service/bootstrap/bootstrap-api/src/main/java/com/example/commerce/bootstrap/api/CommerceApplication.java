package com.example.commerce.bootstrap.api;

import com.example.commerce.application.service.product.ProductFinderService;
import com.example.commerce.application.service.product.ProductManagerService;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import({ProductManagerService.class, ProductFinderService.class})
public class CommerceApplication {
    public static void main(String[] args) {
        SpringApplication.run(CommerceApplication.class, args);
    }
}
