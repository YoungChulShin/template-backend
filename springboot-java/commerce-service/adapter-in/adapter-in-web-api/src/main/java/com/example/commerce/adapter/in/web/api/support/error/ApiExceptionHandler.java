package com.example.commerce.adapter.in.web.api.support.error;

import com.example.commerce.adapter.in.web.api.support.auth.InvalidUserHeaderException;
import com.example.commerce.adapter.in.web.api.support.response.ApiResponse;
import com.example.commerce.application.domain.order.exception.OrderConcurrentModificationException;
import com.example.commerce.application.domain.order.exception.OrderIdempotencyUnavailableException;
import com.example.commerce.application.domain.order.exception.OrderMemberLookupException;
import com.example.commerce.application.domain.order.exception.OrderMemberNotFoundException;
import com.example.commerce.application.domain.order.exception.OrderNotFoundException;
import com.example.commerce.application.domain.order.exception.OrderRequestDuplicatedException;
import com.example.commerce.application.domain.order.exception.OrderStatusNotAllowedException;
import com.example.commerce.application.domain.product.exception.InsufficientStockException;
import com.example.commerce.application.domain.product.exception.ProductNotFoundException;
import com.example.commerce.application.domain.product.exception.ProductNotOnSaleException;
import com.example.commerce.application.support.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.TransactionTimedOutException;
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
    ResponseEntity<ApiResponse<Void>> handleInvalidRequest() {
        return fail(ErrorCode.INVALID_REQUEST);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ApiResponse<Void>> handleInvalidParameters(HandlerMethodValidationException exception) {
        // 반환값 검증 실패는 요청이 아니라 서버의 잘못이다.
        return exception.isForReturnValue() ? handleException(exception) : handleInvalidRequest();
    }

    /** 커넥션 풀이 가득 찼거나, 제한 시간을 넘겼거나, 다른 트랜잭션과 교착에 빠졌거나, DB가 응답하지 않는 경우다. */
    @ExceptionHandler({
        CannotCreateTransactionException.class,
        DataAccessResourceFailureException.class,
        RecoverableDataAccessException.class,
        TransientDataAccessResourceException.class,
        QueryTimeoutException.class,
        PessimisticLockingFailureException.class,
        TransactionTimedOutException.class
    })
    ResponseEntity<ApiResponse<Void>> handleDatabaseUnavailable(Exception exception) {
        log.atWarn()
                .addKeyValue(
                        "cause",
                        NestedExceptionUtils.getMostSpecificCause(exception).toString())
                .log("DB가 제때 응답하지 않아 요청을 처리하지 못했습니다.");
        return fail(ErrorCode.SERVICE_UNAVAILABLE);
    }

    /** 쿼리 중에 연결이 끊기면 롤백도 실패해 원래 예외가 이 예외 안에 담긴다. */
    @ExceptionHandler(TransactionSystemException.class)
    ResponseEntity<ApiResponse<Void>> handleRollbackFailure(TransactionSystemException exception) {
        return switch (exception.getApplicationException()) {
            case DataAccessResourceFailureException cause -> handleDatabaseUnavailable(cause);
            case RecoverableDataAccessException cause -> handleDatabaseUnavailable(cause);
            case null, default -> handleException(exception);
        };
    }

    /** 따로 처리하지 않은 예외도 같은 형식으로 응답한다. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> handleException(Exception exception) {
        // 없는 주소나 지원하지 않는 메서드처럼 Spring MVC가 요청을 거절한 경우다. Allow 같은 응답 헤더를 그대로 유지한다.
        if (exception instanceof ErrorResponse rejected
                && rejected.getStatusCode().is4xxClientError()) {
            var status = HttpStatus.valueOf(rejected.getStatusCode().value());
            return fail(status, errorCode(status), rejected.getHeaders());
        }

        log.error("예상하지 못한 오류가 발생했습니다.", exception);
        return fail(ErrorCode.INTERNAL_ERROR);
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
    ResponseEntity<ApiResponse<Void>> handleProductNotFound(ProductNotFoundException exception) {
        return fail(exception.getErrorCode());
    }

    @ExceptionHandler(OrderNotFoundException.class)
    ResponseEntity<ApiResponse<Void>> handleOrderNotFound(OrderNotFoundException exception) {
        return fail(exception.getErrorCode());
    }

    @ExceptionHandler(OrderStatusNotAllowedException.class)
    ResponseEntity<ApiResponse<Void>> handleOrderStatusNotAllowed(OrderStatusNotAllowedException exception) {
        return fail(exception.getErrorCode());
    }

    @ExceptionHandler(OrderConcurrentModificationException.class)
    ResponseEntity<ApiResponse<Void>> handleOrderConcurrentModification(
            OrderConcurrentModificationException exception) {
        return fail(exception.getErrorCode());
    }

    @ExceptionHandler(OrderMemberNotFoundException.class)
    ResponseEntity<ApiResponse<Void>> handleOrderMemberNotFound(OrderMemberNotFoundException exception) {
        return fail(exception.getErrorCode());
    }

    @ExceptionHandler(ProductNotOnSaleException.class)
    ResponseEntity<ApiResponse<Void>> handleProductNotOnSale(ProductNotOnSaleException exception) {
        return fail(exception.getErrorCode());
    }

    @ExceptionHandler(InsufficientStockException.class)
    ResponseEntity<ApiResponse<Void>> handleInsufficientStock(InsufficientStockException exception) {
        return fail(exception.getErrorCode());
    }

    @ExceptionHandler(OrderMemberLookupException.class)
    ResponseEntity<ApiResponse<Void>> handleOrderMemberLookupFailure(OrderMemberLookupException exception) {
        return fail(exception.getErrorCode());
    }

    @ExceptionHandler(OrderRequestDuplicatedException.class)
    ResponseEntity<ApiResponse<Void>> handleOrderRequestDuplicated(OrderRequestDuplicatedException exception) {
        return fail(exception.getErrorCode());
    }

    @ExceptionHandler(OrderIdempotencyUnavailableException.class)
    ResponseEntity<ApiResponse<Void>> handleOrderIdempotencyUnavailable(
            OrderIdempotencyUnavailableException exception) {
        return fail(exception.getErrorCode());
    }

    private static ResponseEntity<ApiResponse<Void>> fail(ErrorCode errorCode) {
        return fail(ErrorStatus.of(errorCode), errorCode, HttpHeaders.EMPTY);
    }

    private static ResponseEntity<ApiResponse<Void>> fail(HttpStatus status, ErrorCode errorCode, HttpHeaders headers) {
        // 클라이언트가 JSON을 받지 않겠다고 해도 오류 본문은 JSON으로 보낸다.
        return ResponseEntity.status(status)
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.fail(errorCode));
    }
}
