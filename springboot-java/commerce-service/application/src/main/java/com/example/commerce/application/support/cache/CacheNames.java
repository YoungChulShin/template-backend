package com.example.commerce.application.support.cache;

/** 캐시 이름. 보관 시간 등은 설정의 같은 이름 아래에 둔다. */
public final class CacheNames {
    /** 회원 서비스에서 조회한 회원 */
    public static final String MEMBER = "member";

    /** 상품 상세 조회 모델 */
    public static final String PRODUCT_DETAIL = "productDetail";

    private CacheNames() {}
}
