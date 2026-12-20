package com.example.commerce.adapter.in.web.api.order.dto;

import com.example.commerce.application.port.in.order.OrderPlacementCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record PlaceOrderRequest(
        @NotNull(message = "주문자 ID는 필수입니다.")
        @Positive(message = "주문자 ID는 0보다 커야 합니다.")
        @Schema(description = "주문자 회원 ID", example = "42", minimum = "1")
        Long memberId,

        @NotEmpty(message = "주문항목은 한 개 이상이어야 합니다.") @Schema(description = "주문할 상품과 수량")
        List<@NotNull(message = "주문항목은 필수입니다.") @Valid Item> items) {
    public OrderPlacementCommand toCommand() {
        var orderItems = items.stream()
                .map(item -> new OrderPlacementCommand.Item(item.productId(), item.quantity()))
                .toList();

        return new OrderPlacementCommand(memberId, orderItems);
    }

    @Schema(name = "PlaceOrderRequestItem", description = "주문할 상품과 수량")
    public record Item(
            @NotNull(message = "상품 ID는 필수입니다.")
            @Positive(message = "상품 ID는 0보다 커야 합니다.")
            @Schema(description = "상품 ID", example = "10", minimum = "1")
            Long productId,

            @NotNull(message = "주문 수량은 필수입니다.")
            @Positive(message = "주문 수량은 1 이상이어야 합니다.")
            @Schema(description = "주문 수량", example = "2", minimum = "1")
            Integer quantity) {}
}
