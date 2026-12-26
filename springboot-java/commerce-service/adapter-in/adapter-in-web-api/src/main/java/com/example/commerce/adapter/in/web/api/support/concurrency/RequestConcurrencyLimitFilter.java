package com.example.commerce.adapter.in.web.api.support.concurrency;

import com.example.commerce.adapter.in.web.api.support.response.ApiResponse;
import com.example.commerce.application.support.error.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Semaphore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.util.Assert;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/** 동시에 처리하는 API 요청 수를 제한하고, 넘친 요청은 기다리지 않고 거절한다. 거절한 요청도 로그에 남도록 요청 로그 필터 다음에 실행한다. */
@Order(Ordered.LOWEST_PRECEDENCE)
public class RequestConcurrencyLimitFilter extends OncePerRequestFilter {
    private final Semaphore permits;
    private final JsonMapper jsonMapper;

    public RequestConcurrencyLimitFilter(
            @Value("${commerce.http.concurrency-limit}") int concurrencyLimit, JsonMapper jsonMapper) {
        Assert.isTrue(concurrencyLimit > 0, "동시에 처리할 요청 수(commerce.http.concurrency-limit)는 0보다 커야 합니다.");
        this.permits = new Semaphore(concurrencyLimit);
        this.jsonMapper = jsonMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!permits.tryAcquire()) {
            reject(response);
            return;
        }

        try {
            chain.doFilter(request, response);
        } finally {
            permits.release();
        }
    }

    private void reject(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8);
        response.getOutputStream().write(jsonMapper.writeValueAsBytes(ApiResponse.fail(ErrorCode.SERVICE_UNAVAILABLE)));
    }
}
