package com.example.member.adapter.in.web.api.support.error;

import com.example.member.adapter.in.web.api.support.response.ApiResult;
import com.example.member.application.domain.member.exception.DuplicatePhoneNumberException;
import com.example.member.application.domain.member.exception.MemberNotFoundException;
import com.example.member.application.support.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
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
        MethodArgumentTypeMismatchException.class
    })
    ResponseEntity<ApiResult<Void>> handleInvalidRequest() {
        return fail(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ApiResult<Void>> handleInvalidParameters(HandlerMethodValidationException exception) {
        // 반환값 검증 실패는 요청이 아니라 서버의 잘못이다.
        return exception.isForReturnValue() ? handleException(exception) : handleInvalidRequest();
    }

    /** 따로 처리하지 않은 예외도 같은 형식으로 응답한다. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResult<Void>> handleException(Exception exception) {
        // 없는 주소나 지원하지 않는 메서드처럼 Spring MVC가 요청을 거절한 경우다. Allow 같은 응답 헤더를 그대로 유지한다.
        if (exception instanceof ErrorResponse rejected
                && rejected.getStatusCode().is4xxClientError()) {
            var status = HttpStatus.valueOf(rejected.getStatusCode().value());
            return fail(status, errorCode(status), rejected.getHeaders());
        }

        log.error("예상하지 못한 오류가 발생했습니다.", exception);
        return fail(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR);
    }

    private static ErrorCode errorCode(HttpStatus status) {
        return switch (status) {
            case NOT_FOUND -> ErrorCode.RESOURCE_NOT_FOUND;
            case METHOD_NOT_ALLOWED -> ErrorCode.METHOD_NOT_ALLOWED;
            case UNSUPPORTED_MEDIA_TYPE -> ErrorCode.UNSUPPORTED_MEDIA_TYPE;
            default -> ErrorCode.INVALID_REQUEST;
        };
    }

    @ExceptionHandler(MemberNotFoundException.class)
    ResponseEntity<ApiResult<Void>> handleMemberNotFound(MemberNotFoundException exception) {
        return fail(HttpStatus.NOT_FOUND, exception.getErrorCode());
    }

    @ExceptionHandler(DuplicatePhoneNumberException.class)
    ResponseEntity<ApiResult<Void>> handleDuplicatePhoneNumber(DuplicatePhoneNumberException exception) {
        return fail(HttpStatus.CONFLICT, exception.getErrorCode());
    }

    private static ResponseEntity<ApiResult<Void>> fail(HttpStatus status, ErrorCode errorCode) {
        return fail(status, errorCode, HttpHeaders.EMPTY);
    }

    private static ResponseEntity<ApiResult<Void>> fail(HttpStatus status, ErrorCode errorCode, HttpHeaders headers) {
        // 클라이언트가 JSON을 받지 않겠다고 해도 오류 본문은 JSON으로 보낸다.
        return ResponseEntity.status(status)
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResult.fail(errorCode));
    }
}
