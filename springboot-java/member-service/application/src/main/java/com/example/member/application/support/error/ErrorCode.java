package com.example.member.application.support.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    /** 잘못된 요청 */
    INVALID_REQUEST("INVALID_REQUEST", "요청 내용을 확인해 주세요."),
    /** 존재하지 않는 주소 */
    RESOURCE_NOT_FOUND("RESOURCE_NOT_FOUND", "요청한 주소를 찾을 수 없습니다."),
    /** 주소가 지원하지 않는 HTTP 메서드 */
    METHOD_NOT_ALLOWED("METHOD_NOT_ALLOWED", "지원하지 않는 HTTP 메서드입니다."),
    /** 지원하지 않는 요청 본문 형식 */
    UNSUPPORTED_MEDIA_TYPE("UNSUPPORTED_MEDIA_TYPE", "지원하지 않는 요청 본문 형식입니다."),
    /** 예상하지 못한 서버 오류 */
    INTERNAL_ERROR("INTERNAL_ERROR", "일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요."),
    /** 요청이 몰리거나 DB에 연결할 수 없어 처리하지 못함 */
    SERVICE_UNAVAILABLE("SERVICE_UNAVAILABLE", "지금은 요청을 처리할 수 없습니다. 잠시 후 다시 시도해 주세요."),
    /** 이미 가입된 휴대폰 번호 */
    DUPLICATE_PHONE_NUMBER("DUPLICATE_PHONE_NUMBER", "이미 가입된 휴대폰 번호입니다."),
    /** 존재하지 않는 회원 */
    MEMBER_NOT_FOUND("MEMBER_NOT_FOUND", "회원을 찾을 수 없습니다.");

    private final String code;
    private final String message;
}
