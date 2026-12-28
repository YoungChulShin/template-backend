package com.example.commerce.bootstrap.api;

import com.example.commerce.application.service.order.AdminOrderModifyService;
import com.example.commerce.application.service.order.OrderModifyService;
import com.example.commerce.application.service.order.OrderNotificationService;
import com.example.commerce.application.service.order.OrderQueryService;
import com.example.commerce.application.service.product.AdminProductModifyService;
import com.example.commerce.application.service.product.ProductQueryService;
import com.example.commerce.application.support.async.AsyncConfiguration;
import com.example.commerce.application.support.cache.CacheConfiguration;
import com.example.commerce.application.support.transaction.TransactionRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import({
    AsyncConfiguration.class,
    CacheConfiguration.class,
    AdminOrderModifyService.class,
    OrderModifyService.class,
    OrderNotificationService.class,
    OrderQueryService.class,
    AdminProductModifyService.class,
    ProductQueryService.class,
    TransactionRunner.class
})
public class CommerceApplication {
    public static void main(String[] args) {
        SpringApplication.run(CommerceApplication.class, args);
    }
}
