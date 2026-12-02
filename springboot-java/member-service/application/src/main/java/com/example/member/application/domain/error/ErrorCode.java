package com.example.member.application.domain.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    /** 이미 가입된 휴대폰 번호 */
    DUPLICATE_PHONE_NUMBER("DUPLICATE_PHONE_NUMBER", "이미 가입된 휴대폰 번호입니다.");

    private final String code;
    private final String message;
}
