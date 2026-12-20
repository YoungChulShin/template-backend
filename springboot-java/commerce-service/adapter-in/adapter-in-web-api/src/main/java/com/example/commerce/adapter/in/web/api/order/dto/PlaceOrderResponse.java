package com.example.commerce.adapter.in.web.api.order.dto;

import com.example.commerce.application.domain.order.Order;
import io.swagger.v3.oas.annotations.media.Schema;

public record PlaceOrderResponse(
        @Schema(description = "저장된 주문 ID", example = "86", minimum = "1")
        long orderId) {
    public static PlaceOrderResponse from(Order order) {
        return new PlaceOrderResponse(order.getId());
    }
}
