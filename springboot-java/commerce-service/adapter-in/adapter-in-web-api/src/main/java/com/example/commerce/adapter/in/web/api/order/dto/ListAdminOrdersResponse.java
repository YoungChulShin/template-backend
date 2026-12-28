package com.example.commerce.adapter.in.web.api.order.dto;

import com.example.commerce.application.domain.order.OrderStatus;
import com.example.commerce.application.domain.order.OrderSummary;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

/** 운영자 목록의 주문 */
public record ListAdminOrdersResponse(
        @Schema(description = "주문 ID", minimum = "1", example = "86")
        long orderId,

        @Schema(description = "주문자 회원 ID", minimum = "1", example = "42")
        long memberId,

        @Schema(description = "주문 상태", example = "ORDERED") OrderStatus status,

        @Schema(description = "모든 주문항목 금액의 합", example = "25001.00")
        BigDecimal totalAmount,

        @Schema(description = "주문일시(UTC)", example = "2026-12-20T01:23:45.123456Z")
        Instant orderedAt) {
    public static ListAdminOrdersResponse from(OrderSummary order) {
        return new ListAdminOrdersResponse(
                order.orderId(),
                order.memberId(),
                order.status(),
                order.totalAmount().getAmount(),
                order.orderedAt());
    }
}
