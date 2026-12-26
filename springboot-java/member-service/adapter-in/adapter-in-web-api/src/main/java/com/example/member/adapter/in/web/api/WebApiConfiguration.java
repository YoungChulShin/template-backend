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
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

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
    @Bean
    TraceIdHeaderFilter traceIdHeaderFilter(ObjectProvider<Tracer> tracer) {
        return new TraceIdHeaderFilter(tracer.getIfAvailable(() -> Tracer.NOOP));
    }
}
