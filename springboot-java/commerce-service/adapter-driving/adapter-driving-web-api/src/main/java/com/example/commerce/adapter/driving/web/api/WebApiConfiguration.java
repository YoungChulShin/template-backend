package com.example.commerce.adapter.driving.web.api;

import com.example.commerce.adapter.driving.web.api.error.ApiExceptionHandler;
import com.example.commerce.adapter.driving.web.api.product.ProductController;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({ProductController.class, ApiExceptionHandler.class})
public class WebApiConfiguration {}
