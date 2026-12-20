package com.example.commerce.bootstrap.api;

import com.example.commerce.application.service.order.OrderModifyService;
import com.example.commerce.application.service.order.OrderNotificationService;
import com.example.commerce.application.service.order.OrderQueryService;
import com.example.commerce.application.service.product.ProductModifyService;
import com.example.commerce.application.service.product.ProductQueryService;
import com.example.commerce.application.service.support.TransactionRunner;
import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import({
    OrderModifyService.class,
    OrderNotificationService.class,
    OrderQueryService.class,
    ProductModifyService.class,
    ProductQueryService.class,
    TransactionRunner.class
})
public class CommerceApplication {
    public static void main(String[] args) {
        SpringApplication.run(CommerceApplication.class, args);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
