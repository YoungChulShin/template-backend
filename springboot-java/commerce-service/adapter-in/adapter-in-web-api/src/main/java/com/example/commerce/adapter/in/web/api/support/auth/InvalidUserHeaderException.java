package com.example.commerce.adapter.in.web.api.support.auth;

/** 사용자 헤더가 없거나 유효하지 않은 경우 */
public class InvalidUserHeaderException extends RuntimeException {
    InvalidUserHeaderException(Throwable cause) {
        super("사용자 헤더가 없거나 유효하지 않습니다.", cause);
    }
}
