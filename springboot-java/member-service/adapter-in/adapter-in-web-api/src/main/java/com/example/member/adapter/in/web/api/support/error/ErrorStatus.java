package com.example.member.adapter.in.web.api.support.error;

import com.example.member.application.support.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 오류 코드의 HTTP 상태. 오류 응답과 OpenAPI 문서가 함께 쓴다. */
final class ErrorStatus {
    private ErrorStatus() {}

    static HttpStatus of(ErrorCode errorCode) {
        return switch (errorCode) {
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case RESOURCE_NOT_FOUND, MEMBER_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case METHOD_NOT_ALLOWED -> HttpStatus.METHOD_NOT_ALLOWED;
            case DUPLICATE_PHONE_NUMBER -> HttpStatus.CONFLICT;
            case UNSUPPORTED_MEDIA_TYPE -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
            case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
            case SERVICE_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
    }
}
