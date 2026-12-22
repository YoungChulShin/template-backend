package com.example.commerce.adapter.in.web.api;

import com.example.commerce.adapter.in.web.api.auth.UserArgumentResolver;
import com.example.commerce.adapter.in.web.api.auth.UserHeaderDocumentation;
import com.example.commerce.adapter.in.web.api.error.ApiExceptionHandler;
import com.example.commerce.adapter.in.web.api.order.OrderController;
import com.example.commerce.adapter.in.web.api.product.ProductController;
import java.util.List;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({OrderController.class, ProductController.class, ApiExceptionHandler.class, UserHeaderDocumentation.class})
public class WebApiConfiguration implements WebMvcConfigurer {
    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new UserArgumentResolver());
    }
}
