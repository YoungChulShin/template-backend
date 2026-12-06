package com.example.commerce.application.domain.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    /** 잘못된 요청 */
    INVALID_REQUEST("INVALID_REQUEST", "요청 내용을 확인해 주세요.");

    private final String code;
    private final String message;
}
