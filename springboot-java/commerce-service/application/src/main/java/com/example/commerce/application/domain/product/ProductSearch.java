package com.example.commerce.application.domain.product;

import java.util.Optional;
import org.springframework.util.Assert;

/** 상품 목록 조회 조건. lastProductId는 마지막으로 본 상품이며, 그다음 상품부터 조회한다. 없으면 처음부터 조회한다. */
public record ProductSearch(Optional<SaleStatus> saleStatus, Optional<Long> lastProductId, int size) {
    public static final int MAX_SIZE = 100;

    public ProductSearch {
        Assert.notNull(saleStatus, "상품 판매 상태 필터는 Optional로 전달해야 합니다.");
        Assert.notNull(lastProductId, "마지막 상품 ID는 Optional로 전달해야 합니다.");
        Assert.isTrue(lastProductId.orElse(1L) > 0, "마지막 상품 ID는 0보다 커야 합니다.");
        Assert.isTrue(size >= 1 && size <= MAX_SIZE, "상품 목록 조회 개수는 1 이상 100 이하여야 합니다.");
    }
}
