package com.example.commerce.adapter.driving.web.api.product.dto;

import com.example.commerce.application.domain.product.Product;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

public record UpdateProductResponse(
        @Schema(description = "상품 ID", minimum = "1", example = "42")
        long id,

        @Schema(description = "수정된 상품 이름", example = "보온 텀블러")
        String name,

        @Schema(description = "수정된 상품 가격", example = "11000.50")
        BigDecimal price) {
    public static UpdateProductResponse from(Product product) {
        return new UpdateProductResponse(
                product.getId(), product.getName(), product.getPrice().getAmount());
    }
}
