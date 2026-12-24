package com.example.commerce.application.domain.product;

import com.example.commerce.application.domain.shared.Money;
import org.springframework.util.Assert;

/** 상품 상세 조회 모델. 캐시한 값일 수 있으므로 화면 표시에만 쓰고, 주문이나 상품 변경의 판단에는 쓰지 않는다. */
public record ProductDetail(long id, String name, Money price, int stockQuantity, SaleStatus saleStatus) {
    public ProductDetail {
        Assert.isTrue(id > 0, "상품 ID는 0보다 커야 합니다.");
        Assert.hasText(name, "상품 이름은 필수입니다.");
        Assert.notNull(price, "상품 가격은 필수입니다.");
        Assert.notNull(saleStatus, "상품 판매 상태는 필수입니다.");
    }

    public static ProductDetail from(Product product) {
        return new ProductDetail(
                product.getId(),
                product.getName(),
                product.getPrice(),
                product.getStockQuantity(),
                product.getSaleStatus());
    }
}
