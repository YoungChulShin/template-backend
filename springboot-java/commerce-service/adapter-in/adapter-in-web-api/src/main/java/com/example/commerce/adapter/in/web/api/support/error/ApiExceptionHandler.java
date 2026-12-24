package com.example.commerce.adapter.in.web.api.support.error;

import com.example.commerce.adapter.in.web.api.support.auth.InvalidUserHeaderException;
import com.example.commerce.application.domain.order.exception.OrderConcurrentModificationException;
import com.example.commerce.application.domain.order.exception.OrderMemberLookupException;
import com.example.commerce.application.domain.order.exception.OrderMemberNotFoundException;
import com.example.commerce.application.domain.order.exception.OrderNotFoundException;
import com.example.commerce.application.domain.order.exception.OrderStatusNotAllowedException;
import com.example.commerce.application.domain.product.exception.InsufficientStockException;
import com.example.commerce.application.domain.product.exception.ProductNotFoundException;
import com.example.commerce.application.domain.product.exception.ProductNotOnSaleException;
import com.example.commerce.application.support.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class,
        MissingRequestHeaderException.class,
        InvalidUserHeaderException.class
    })
    ApiProblemDetail handleInvalidRequest() {
        return new ApiProblemDetail(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ApiProblemDetail> handleInvalidParameters(HandlerMethodValidationException exception) {
        // 반환값 검증 실패는 요청이 아니라 서버의 잘못이다.
        return exception.isForReturnValue()
                ? handleException(exception)
                : ResponseEntity.badRequest().body(handleInvalidRequest());
    }

    /** 따로 처리하지 않은 예외도 같은 형식으로 응답한다. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiProblemDetail> handleException(Exception exception) {
        // 없는 주소나 지원하지 않는 메서드처럼 Spring MVC가 요청을 거절한 경우다. Allow 같은 응답 헤더를 그대로 유지한다.
        if (exception instanceof ErrorResponse rejected
                && rejected.getStatusCode().is4xxClientError()) {
            var status = HttpStatus.valueOf(rejected.getStatusCode().value());
            return ResponseEntity.status(status)
                    .headers(rejected.getHeaders())
                    .body(new ApiProblemDetail(status, errorCode(status)));
        }

        log.error("예상하지 못한 오류가 발생했습니다.", exception);
        return ResponseEntity.internalServerError()
                .body(new ApiProblemDetail(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR));
    }

    private static ErrorCode errorCode(HttpStatus status) {
        return switch (status) {
            case NOT_FOUND -> ErrorCode.RESOURCE_NOT_FOUND;
            case METHOD_NOT_ALLOWED -> ErrorCode.METHOD_NOT_ALLOWED;
            case UNSUPPORTED_MEDIA_TYPE -> ErrorCode.UNSUPPORTED_MEDIA_TYPE;
            default -> ErrorCode.INVALID_REQUEST;
        };
    }

    @ExceptionHandler(ProductNotFoundException.class)
    ApiProblemDetail handleProductNotFound(ProductNotFoundException exception) {
        return new ApiProblemDetail(HttpStatus.NOT_FOUND, exception.getErrorCode());
    }

    @ExceptionHandler(OrderNotFoundException.class)
    ApiProblemDetail handleOrderNotFound(OrderNotFoundException exception) {
        return new ApiProblemDetail(HttpStatus.NOT_FOUND, exception.getErrorCode());
    }

    @ExceptionHandler(OrderStatusNotAllowedException.class)
    ApiProblemDetail handleOrderStatusNotAllowed(OrderStatusNotAllowedException exception) {
        return new ApiProblemDetail(HttpStatus.CONFLICT, exception.getErrorCode());
    }

    @ExceptionHandler(OrderConcurrentModificationException.class)
    ApiProblemDetail handleOrderConcurrentModification(OrderConcurrentModificationException exception) {
        return new ApiProblemDetail(HttpStatus.CONFLICT, exception.getErrorCode());
    }

    @ExceptionHandler(OrderMemberNotFoundException.class)
    ApiProblemDetail handleOrderMemberNotFound(OrderMemberNotFoundException exception) {
        return new ApiProblemDetail(HttpStatus.NOT_FOUND, exception.getErrorCode());
    }

    @ExceptionHandler(ProductNotOnSaleException.class)
    ApiProblemDetail handleProductNotOnSale(ProductNotOnSaleException exception) {
        return new ApiProblemDetail(HttpStatus.CONFLICT, exception.getErrorCode());
    }

    @ExceptionHandler(InsufficientStockException.class)
    ApiProblemDetail handleInsufficientStock(InsufficientStockException exception) {
        return new ApiProblemDetail(HttpStatus.CONFLICT, exception.getErrorCode());
    }

    @ExceptionHandler(OrderMemberLookupException.class)
    ApiProblemDetail handleOrderMemberLookupFailure(OrderMemberLookupException exception) {
        return new ApiProblemDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getErrorCode());
    }
}
