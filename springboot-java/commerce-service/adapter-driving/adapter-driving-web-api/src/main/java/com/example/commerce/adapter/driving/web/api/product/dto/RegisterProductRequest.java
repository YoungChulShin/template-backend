package com.example.commerce.adapter.driving.web.api.product.dto;

import com.example.commerce.application.domain.product.RegisterProductCommand;
import com.example.commerce.application.domain.shared.Money;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import org.hibernate.validator.constraints.CodePointLength;

public record RegisterProductRequest(
        @NotBlank(message = "상품 이름은 필수입니다.")
        @CodePointLength(max = 255, message = "상품 이름은 255자 이하여야 합니다.")
        @Schema(description = "상품 이름", maxLength = 255, example = "텀블러")
        String name,

        @NotNull(message = "상품 가격은 필수입니다.")
        @PositiveOrZero(message = "상품 가격은 0 이상이어야 합니다.")
        @Digits(integer = 17, fraction = 2, message = "상품 가격은 정수 17자리와 소수 2자리 이하여야 합니다.")
        @Schema(
                description = "상품 한 개의 판매 가격",
                minimum = "0",
                maximum = "99999999999999999.99",
                multipleOf = 0.01,
                example = "12500.50")
        BigDecimal price,

        @NotNull(message = "상품 재고 수량은 필수입니다.")
        @PositiveOrZero(message = "상품 재고 수량은 0 이상이어야 합니다.")
        @Schema(description = "초기 재고 수량", minimum = "0", example = "20")
        Integer stockQuantity) {
    public RegisterProductRequest {
        if (price != null && price.scale() > 2) {
            price = price.stripTrailingZeros();
        }
    }

    public RegisterProductCommand toCommand() {
        return new RegisterProductCommand(name, Money.of(price), stockQuantity);
    }
}
