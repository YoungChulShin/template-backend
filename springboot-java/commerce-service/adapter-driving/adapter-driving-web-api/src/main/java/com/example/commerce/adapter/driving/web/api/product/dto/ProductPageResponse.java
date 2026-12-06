package com.example.commerce.adapter.driving.web.api.product.dto;

import com.example.commerce.application.domain.product.ProductPage;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ProductPageResponse(
        @Schema(description = "상품 목록") List<ProductResponse> items,

        @Schema(description = "0부터 시작하는 페이지 번호", example = "0")
        int page,

        @Schema(description = "페이지당 상품 수", example = "20") int size,

        @Schema(description = "조회 조건에 해당하는 전체 상품 수", example = "42")
        long totalElements) {
    public static ProductPageResponse from(ProductPage page) {
        var products = page.items().stream().map(ProductResponse::from).toList();

        return new ProductPageResponse(products, page.page(), page.size(), page.totalElements());
    }
}
