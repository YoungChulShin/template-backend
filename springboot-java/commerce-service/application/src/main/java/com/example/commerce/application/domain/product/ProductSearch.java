package com.example.commerce.application.domain.product;

import java.util.Optional;
import org.springframework.util.Assert;

public record ProductSearch(Optional<SaleStatus> saleStatus, int page, int size) {
    public static final int MAX_SIZE = 100;
    public static final int MAX_PAGE = Integer.MAX_VALUE / MAX_SIZE;

    public ProductSearch {
        Assert.notNull(saleStatus, "상품 판매 상태 필터는 Optional로 전달해야 합니다.");
        Assert.isTrue(page >= 0 && page <= MAX_PAGE, "상품 목록 페이지가 허용 범위를 벗어났습니다.");
        Assert.isTrue(size >= 1 && size <= MAX_SIZE, "상품 목록 페이지 크기는 1 이상 100 이하여야 합니다.");
    }
}
