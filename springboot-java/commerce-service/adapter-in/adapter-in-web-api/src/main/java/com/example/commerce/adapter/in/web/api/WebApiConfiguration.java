package com.example.commerce.adapter.in.web.api;

import com.example.commerce.adapter.in.web.api.order.OrderController;
import com.example.commerce.adapter.in.web.api.product.ProductController;
import com.example.commerce.adapter.in.web.api.support.auth.UserArgumentResolver;
import com.example.commerce.adapter.in.web.api.support.auth.UserHeaderDocumentation;
import com.example.commerce.adapter.in.web.api.support.concurrency.RequestConcurrencyLimitFilter;
import com.example.commerce.adapter.in.web.api.support.error.ApiErrorsDocumentation;
import com.example.commerce.adapter.in.web.api.support.error.ApiExceptionHandler;
import com.example.commerce.adapter.in.web.api.support.logging.HttpLoggingFilter;
import com.example.commerce.adapter.in.web.api.support.request.RequestBodySizeLimit;
import com.example.commerce.adapter.in.web.api.support.trace.TraceIdHeaderFilter;
import io.micrometer.tracing.Tracer;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({
    OrderController.class,
    ProductController.class,
    ApiErrorsDocumentation.class,
    ApiExceptionHandler.class,
    HttpLoggingFilter.class,
    RequestBodySizeLimit.class,
    RequestConcurrencyLimitFilter.class,
    UserHeaderDocumentation.class
})
public class WebApiConfiguration implements WebMvcConfigurer {
    @Bean
    TraceIdHeaderFilter traceIdHeaderFilter(ObjectProvider<Tracer> tracer) {
        return new TraceIdHeaderFilter(tracer.getIfAvailable(() -> Tracer.NOOP));
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new UserArgumentResolver());
    }
}
