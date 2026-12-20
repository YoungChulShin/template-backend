package com.example.commerce.adapter.in.web.api;

import com.example.commerce.adapter.in.web.api.error.ApiExceptionHandler;
import com.example.commerce.adapter.in.web.api.order.OrderController;
import com.example.commerce.adapter.in.web.api.product.ProductController;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({OrderController.class, ProductController.class, ApiExceptionHandler.class})
public class WebApiConfiguration {}
