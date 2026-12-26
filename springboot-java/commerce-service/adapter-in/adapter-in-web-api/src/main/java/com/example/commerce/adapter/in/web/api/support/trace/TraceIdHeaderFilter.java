package com.example.commerce.adapter.in.web.api.support.trace;

import io.micrometer.tracing.Tracer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

/** 문의받은 요청의 로그를 찾을 수 있도록 모든 응답 헤더에 trace ID를 담는다. */
@Order(Ordered.LOWEST_PRECEDENCE - 2)
@RequiredArgsConstructor
public class TraceIdHeaderFilter extends OncePerRequestFilter {
    static final String TRACE_ID_HEADER = "Trace-Id";

    private final Tracer tracer;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var context = tracer.currentTraceContext().context();
        // 응답 본문을 쓰기 시작하면 헤더를 추가할 수 없으므로 요청을 처리하기 전에 담는다.
        if (context != null) {
            response.setHeader(TRACE_ID_HEADER, context.traceId());
        }

        chain.doFilter(request, response);
    }
}
