package com.example.commerce.adapter.in.web.api.product.dto;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.SaleStatus;
import com.example.commerce.application.support.page.Page;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

public record ListProductsResponse(
        @Schema(description = "상품 목록") List<Item> items,

        @Schema(description = "0부터 시작하는 페이지 번호", example = "0")
        int page,

        @Schema(description = "페이지당 상품 수", example = "20") int size,

        @Schema(description = "조회 조건에 해당하는 전체 상품 수", example = "42")
        long totalElements) {
    public static ListProductsResponse from(Page<Product> page) {
        var products = page.items().stream().map(Item::from).toList();

        return new ListProductsResponse(products, page.page(), page.size(), page.totalElements());
    }

    @Schema(name = "ListProductsResponseItem", description = "목록의 상품")
    public record Item(
            @Schema(description = "상품 ID", minimum = "1", example = "42")
            long id,

            @Schema(description = "상품 이름", example = "텀블러") String name,

            @Schema(description = "상품 한 개의 판매 가격", example = "12500.50")
            BigDecimal price,

            @Schema(description = "판매 가능한 재고 수량", minimum = "0", example = "20")
            int stockQuantity,

            @Schema(description = "상품 판매 상태", example = "ON_SALE")
            SaleStatus saleStatus) {
        static Item from(Product product) {
            return new Item(
                    product.getId(),
                    product.getName(),
                    product.getPrice().getAmount(),
                    product.getStockQuantity(),
                    product.getSaleStatus());
        }
    }
}
