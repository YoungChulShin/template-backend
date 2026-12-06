package com.example.commerce.adapter.driving.web.api.product.dto;

import com.example.commerce.application.domain.product.Product;
import io.swagger.v3.oas.annotations.media.Schema;

public record RegisterProductResponse(
        @Schema(description = "생성된 상품 ID", minimum = "1", example = "42")
        long id) {
    public static RegisterProductResponse from(Product product) {
        return new RegisterProductResponse(product.getId());
    }
}
