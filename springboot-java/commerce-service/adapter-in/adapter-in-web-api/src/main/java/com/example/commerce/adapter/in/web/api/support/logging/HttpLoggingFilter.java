package com.example.commerce.adapter.in.web.api.support.logging;

import com.example.commerce.adapter.in.web.api.support.auth.UserArgumentResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.ContentCachingResponseWrapper;
import org.springframework.web.util.ServletRequestPathUtils;

/** API 요청과 응답을 한 줄씩 로그로 남긴다. 본문은 설정한 필드의 값을 가려 남긴다. */
@Order(Ordered.LOWEST_PRECEDENCE - 1)
public class HttpLoggingFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(HttpLoggingFilter.class);
    private static final int MAX_REQUEST_BODY_BYTES = 10 * 1024;

    private final LogBodyFormatter bodyFormatter;

    private final ObjectProvider<RequestMappingHandlerMapping> handlerMapping;

    /** 필터는 Spring MVC보다 먼저 만들어지므로 핸들러 매핑은 요청을 처리할 때 가져온다. */
    public HttpLoggingFilter(
            @Value("${commerce.http-logging.masked-fields}") Set<String> maskedFields,
            @Qualifier("requestMappingHandlerMapping") ObjectProvider<RequestMappingHandlerMapping> handlerMapping) {
        this.bodyFormatter = new LogBodyFormatter(maskedFields);
        this.handlerMapping = handlerMapping;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var startedAt = System.nanoTime();
        var urlPattern = urlPattern(request);
        var loggedRequest = logRequest(request, urlPattern);

        var cachedResponse = new ContentCachingResponseWrapper(response);
        // 처리하지 못한 예외는 필터를 벗어난 뒤 500 응답이 된다.
        var status = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
        try {
            chain.doFilter(loggedRequest, cachedResponse);
            status = cachedResponse.getStatus();
        } finally {
            logResponse(request, cachedResponse, urlPattern, status, startedAt);
        }
        cachedResponse.copyBodyToResponse();
    }

    /** 응답하지 못한 요청도 본문을 확인할 수 있도록 처리하기 전에 본문을 읽어 남긴다. */
    private HttpServletRequest logRequest(HttpServletRequest request, Optional<String> urlPattern) throws IOException {
        var event = event(Level.INFO, request, urlPattern);
        var loggedRequest = request;
        try {
            if (LogBodyFormatter.isJson(request.getContentType())) {
                var rereadable = new RereadableRequest(request, MAX_REQUEST_BODY_BYTES + 1);
                addRequestBody(event, rereadable);
                loggedRequest = rereadable;
            }
        } finally {
            event.log("요청 {} {}", request.getMethod(), request.getRequestURI());
        }

        return loggedRequest;
    }

    private void addRequestBody(LoggingEventBuilder event, RereadableRequest request) {
        if (request.head().length > MAX_REQUEST_BODY_BYTES) {
            // 잘린 JSON은 해석해 가릴 수 없으므로 원문을 남기지 않는다.
            event.addKeyValue("request_body", "(" + MAX_REQUEST_BODY_BYTES + "바이트를 넘는 본문)");
            return;
        }

        bodyFormatter
                .format(request.getContentType(), request.head())
                .ifPresent(body -> event.addKeyValue("request_body", body));
    }

    private void logResponse(
            HttpServletRequest request,
            ContentCachingResponseWrapper response,
            Optional<String> urlPattern,
            int status,
            long startedAt) {
        var level = status >= HttpServletResponse.SC_INTERNAL_SERVER_ERROR ? Level.ERROR : Level.INFO;
        var event = event(level, request, urlPattern)
                .addKeyValue("http_status", status)
                .addKeyValue("elapsed_ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt));
        bodyFormatter
                .format(response.getContentType(), response.getContentAsByteArray())
                .ifPresent(body -> event.addKeyValue("response_body", body));

        event.log("응답 {} {} {}", request.getMethod(), request.getRequestURI(), status);
    }

    /** 요청 로그에도 남길 수 있도록 처리할 컨트롤러를 미리 찾는다. 찾지 못해도 요청 처리에는 영향을 주지 않는다. */
    private Optional<String> urlPattern(HttpServletRequest request) {
        try {
            ServletRequestPathUtils.parseAndCache(request);
            if (handlerMapping.getObject().getHandler(request) == null) {
                return Optional.empty();
            }
        } catch (Exception exception) {
            // 지원하지 않는 메서드나 미디어 타입이다. 실제 오류 응답은 이후 Spring MVC가 만든다.
            return Optional.empty();
        }

        return Optional.ofNullable(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE))
                .map(Object::toString);
    }

    private static LoggingEventBuilder event(Level level, HttpServletRequest request, Optional<String> urlPattern) {
        var event = log.atLevel(level)
                .addKeyValue("http_method", request.getMethod())
                .addKeyValue("url_path", request.getRequestURI());

        // 헤더는 검증하기 전의 값이므로 숫자일 때만 남긴다.
        var userId = request.getHeader(UserArgumentResolver.USER_ID_HEADER);
        if (userId != null && userId.matches("\\d{1,19}")) {
            event.addKeyValue("user_id", userId);
        }

        urlPattern.ifPresent(pattern -> event.addKeyValue("url_pattern", pattern));

        return event;
    }
}
