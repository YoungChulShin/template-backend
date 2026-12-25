package com.example.commerce.application.support.error;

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
    /** 존재하지 않는 상품 */
    PRODUCT_NOT_FOUND("PRODUCT_NOT_FOUND", "상품을 찾을 수 없습니다."),
    /** 판매 중이 아닌 상품 */
    PRODUCT_NOT_ON_SALE("PRODUCT_NOT_ON_SALE", "판매 중인 상품만 주문할 수 있습니다."),
    /** 상품 재고 부족 */
    INSUFFICIENT_STOCK("INSUFFICIENT_STOCK", "상품 재고가 부족합니다."),
    /** 존재하지 않거나 요청한 회원의 것이 아닌 주문 */
    ORDER_NOT_FOUND("ORDER_NOT_FOUND", "주문을 찾을 수 없습니다."),
    /** 현재 주문 상태에서 허용되지 않는 처리 */
    ORDER_STATUS_NOT_ALLOWED("ORDER_STATUS_NOT_ALLOWED", "현재 주문 상태에서는 처리할 수 없습니다."),
    /** 다른 요청이 주문을 먼저 변경함 */
    ORDER_CONCURRENT_MODIFICATION("ORDER_CONCURRENT_MODIFICATION", "다른 요청이 주문을 먼저 변경했습니다. 다시 시도해 주세요."),
    /** 존재하지 않는 주문자 */
    ORDER_MEMBER_NOT_FOUND("ORDER_MEMBER_NOT_FOUND", "주문할 회원을 찾을 수 없습니다."),
    /** 회원 서비스 조회 실패 */
    ORDER_MEMBER_LOOKUP_UNAVAILABLE("ORDER_MEMBER_LOOKUP_UNAVAILABLE", "주문자 정보를 확인할 수 없습니다."),
    /** 이미 받은 주문 요청 */
    ORDER_REQUEST_DUPLICATED("ORDER_REQUEST_DUPLICATED", "이미 처리했거나 처리 중인 주문 요청입니다."),
    /** 중복 요청 여부를 확인할 수 없음 */
    ORDER_IDEMPOTENCY_UNAVAILABLE("ORDER_IDEMPOTENCY_UNAVAILABLE", "일시적으로 주문할 수 없습니다. 잠시 후 다시 시도해 주세요.");

    private final String code;
    private final String message;
}
