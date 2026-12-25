package com.example.commerce.adapter.in.web.api.support.error;

import com.example.commerce.application.support.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 오류 코드의 HTTP 상태. 오류 응답과 OpenAPI 문서가 함께 쓴다. */
final class ErrorStatus {
    private ErrorStatus() {}

    static HttpStatus of(ErrorCode errorCode) {
        return switch (errorCode) {
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case RESOURCE_NOT_FOUND, PRODUCT_NOT_FOUND, ORDER_NOT_FOUND, ORDER_MEMBER_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case METHOD_NOT_ALLOWED -> HttpStatus.METHOD_NOT_ALLOWED;
            case PRODUCT_NOT_ON_SALE,
                    INSUFFICIENT_STOCK,
                    ORDER_STATUS_NOT_ALLOWED,
                    ORDER_CONCURRENT_MODIFICATION,
                    ORDER_REQUEST_DUPLICATED -> HttpStatus.CONFLICT;
            case UNSUPPORTED_MEDIA_TYPE -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
            case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
            case SERVICE_UNAVAILABLE, ORDER_MEMBER_LOOKUP_UNAVAILABLE, ORDER_IDEMPOTENCY_UNAVAILABLE ->
                HttpStatus.SERVICE_UNAVAILABLE;
        };
    }
}
