package com.example.commerce.adapter.in.web.api;

import com.example.commerce.adapter.in.web.api.order.AdminOrderController;
import com.example.commerce.adapter.in.web.api.order.OrderController;
import com.example.commerce.adapter.in.web.api.product.AdminProductController;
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
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({
    AdminOrderController.class,
    AdminProductController.class,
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
    /** 숫자를 문자열로, 문자열을 숫자로 바꿔 받지 않고, 한 객체에 같은 이름이 두 번 나와도 형식 오류로 거부한다. */
    @Bean
    JsonMapperBuilderCustomizer strictJson() {
        return builder -> builder.enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                .withCoercionConfig(
                        LogicalType.Textual,
                        config -> config.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                                .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                                .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail));
    }

    @Bean
    TraceIdHeaderFilter traceIdHeaderFilter(ObjectProvider<Tracer> tracer) {
        return new TraceIdHeaderFilter(tracer.getIfAvailable(() -> Tracer.NOOP));
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new UserArgumentResolver());
    }
}
