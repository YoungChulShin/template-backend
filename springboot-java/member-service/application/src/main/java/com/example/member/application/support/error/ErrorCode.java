package com.example.member.application.support.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    /** 잘못된 요청 */
    INVALID_REQUEST("INVALID_REQUEST", "요청 내용을 확인해 주세요."),
    /** 이미 가입된 휴대폰 번호 */
    DUPLICATE_PHONE_NUMBER("DUPLICATE_PHONE_NUMBER", "이미 가입된 휴대폰 번호입니다."),
    /** 존재하지 않는 회원 */
    MEMBER_NOT_FOUND("MEMBER_NOT_FOUND", "회원을 찾을 수 없습니다.");

    private final String code;
    private final String message;
}
