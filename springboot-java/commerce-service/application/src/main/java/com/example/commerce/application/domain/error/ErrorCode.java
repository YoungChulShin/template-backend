package com.example.commerce.application.domain.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    /** 잘못된 요청 */
    INVALID_REQUEST("INVALID_REQUEST", "요청 내용을 확인해 주세요."),
    /** 존재하지 않는 상품 */
    PRODUCT_NOT_FOUND("PRODUCT_NOT_FOUND", "상품을 찾을 수 없습니다."),
    /** 판매 중이 아닌 상품 */
    PRODUCT_NOT_ON_SALE("PRODUCT_NOT_ON_SALE", "판매 중인 상품만 주문할 수 있습니다."),
    /** 상품 재고 부족 */
    INSUFFICIENT_STOCK("INSUFFICIENT_STOCK", "상품 재고가 부족합니다."),
    /** 상품 동시 변경 충돌 */
    PRODUCT_CONCURRENT_MODIFICATION("PRODUCT_CONCURRENT_MODIFICATION", "상품 정보가 변경되었습니다. 다시 조회해 주세요."),
    /** 존재하지 않는 주문자 */
    ORDER_MEMBER_NOT_FOUND("ORDER_MEMBER_NOT_FOUND", "주문할 회원을 찾을 수 없습니다."),
    /** 회원 서비스 조회 실패 */
    ORDER_MEMBER_LOOKUP_UNAVAILABLE("ORDER_MEMBER_LOOKUP_UNAVAILABLE", "주문자 정보를 확인할 수 없습니다.");

    private final String code;
    private final String message;
}
