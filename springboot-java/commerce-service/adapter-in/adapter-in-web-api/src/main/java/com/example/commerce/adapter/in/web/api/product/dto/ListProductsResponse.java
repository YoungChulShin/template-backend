package com.example.commerce.adapter.in.web.api.product.dto;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.SaleStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** 목록의 상품 */
public record ListProductsResponse(
        @Schema(description = "상품 ID", minimum = "1", example = "42")
        long id,

        @Schema(description = "상품 이름", example = "텀블러") String name,

        @Schema(description = "상품 한 개의 판매 가격", example = "12500.50")
        BigDecimal price,

        @Schema(description = "판매 가능한 재고 수량", minimum = "0", example = "20")
        int stockQuantity,

        @Schema(description = "상품 판매 상태", example = "ON_SALE")
        SaleStatus saleStatus) {
    public static ListProductsResponse from(Product product) {
        return new ListProductsResponse(
                product.getId(),
                product.getName(),
                product.getPrice().getAmount(),
                product.getStockQuantity(),
                product.getSaleStatus());
    }
}
