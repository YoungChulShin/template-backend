package com.example.commerce.adapter.in.web.api.order.dto;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderItem;
import com.example.commerce.application.domain.order.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record FindAdminOrderResponse(
        @Schema(description = "주문 ID", minimum = "1", example = "86")
        long orderId,

        @Schema(description = "주문자 회원 ID", minimum = "1", example = "42")
        long memberId,

        @Schema(description = "주문 상태", example = "ORDERED") OrderStatus status,

        @Schema(description = "모든 주문항목 금액의 합", example = "25001.00")
        BigDecimal totalAmount,

        @Schema(description = "주문일시(UTC)", example = "2026-12-20T01:23:45.123456Z")
        Instant orderedAt,

        @Schema(description = "주문항목 목록") List<Item> items) {
    public static FindAdminOrderResponse from(Order order) {
        return new FindAdminOrderResponse(
                order.getId(),
                order.getMemberId(),
                order.getStatus(),
                order.getTotalAmount().getAmount(),
                order.getOrderedAt(),
                order.getItems().stream().map(Item::from).toList());
    }

    @Schema(name = "FindAdminOrderResponseItem", description = "주문항목")
    public record Item(
            @Schema(description = "상품 ID", minimum = "1", example = "10")
            long productId,

            @Schema(description = "주문 시점의 상품 이름", example = "텀블러")
            String productName,

            @Schema(description = "주문 시점의 상품 한 개 가격", example = "12500.50")
            BigDecimal orderPrice,

            @Schema(description = "주문 수량", minimum = "1", example = "2")
            int quantity,

            @Schema(description = "주문 가격 × 수량", example = "25001.00")
            BigDecimal itemAmount) {
        static Item from(OrderItem item) {
            return new Item(
                    item.getProductId(),
                    item.getProductName(),
                    item.getOrderPrice().getAmount(),
                    item.getQuantity(),
                    item.getItemAmount().getAmount());
        }
    }
}
