package com.example.member.adapter.in.web.api;

import com.example.member.adapter.in.web.api.member.MemberController;
import com.example.member.adapter.in.web.api.support.concurrency.RequestConcurrencyLimitFilter;
import com.example.member.adapter.in.web.api.support.error.ApiErrorsDocumentation;
import com.example.member.adapter.in.web.api.support.error.ApiExceptionHandler;
import com.example.member.adapter.in.web.api.support.logging.HttpLoggingFilter;
import com.example.member.adapter.in.web.api.support.request.RequestBodySizeLimit;
import com.example.member.adapter.in.web.api.support.trace.TraceIdHeaderFilter;
import io.micrometer.tracing.Tracer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({
    MemberController.class,
    ApiErrorsDocumentation.class,
    ApiExceptionHandler.class,
    HttpLoggingFilter.class,
    RequestBodySizeLimit.class,
    RequestConcurrencyLimitFilter.class
})
public class WebApiConfiguration {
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
}
