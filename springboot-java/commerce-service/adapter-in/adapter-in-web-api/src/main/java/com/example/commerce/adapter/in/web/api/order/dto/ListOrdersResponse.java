package com.example.commerce.adapter.in.web.api.order.dto;

import com.example.commerce.application.domain.order.OrderStatus;
import com.example.commerce.application.domain.order.OrderSummary;
import com.example.commerce.application.support.page.Page;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ListOrdersResponse(
        @Schema(description = "최신순 주문 목록") List<Item> items,

        @Schema(description = "0부터 시작하는 페이지 번호", example = "0")
        int page,

        @Schema(description = "페이지당 주문 수", example = "20") int size,

        @Schema(description = "조회 조건에 해당하는 전체 주문 수", example = "42")
        long totalElements) {
    public static ListOrdersResponse from(Page<OrderSummary> page) {
        var orders = page.items().stream().map(Item::from).toList();

        return new ListOrdersResponse(orders, page.page(), page.size(), page.totalElements());
    }

    @Schema(name = "ListOrdersResponseItem", description = "목록의 주문")
    public record Item(
            @Schema(description = "주문 ID", minimum = "1", example = "86")
            long orderId,

            @Schema(description = "주문 상태", example = "ORDERED")
            OrderStatus status,

            @Schema(description = "모든 주문항목 금액의 합", example = "25001.00")
            BigDecimal totalAmount,

            @Schema(description = "주문일시(UTC)", example = "2026-12-20T01:23:45.123456Z")
            Instant orderedAt) {
        static Item from(OrderSummary order) {
            return new Item(order.orderId(), order.status(), order.totalAmount().getAmount(), order.orderedAt());
        }
    }
}
