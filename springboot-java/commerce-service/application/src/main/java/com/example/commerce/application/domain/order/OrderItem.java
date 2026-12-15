package com.example.commerce.application.domain.order;

import com.example.commerce.application.domain.shared.Money;
import lombok.Getter;
import org.springframework.util.Assert;

@Getter
public final class OrderItem {
    private final long productId;
    private final Money orderPrice;
    private final int quantity;

    OrderItem(long productId, Money orderPrice, int quantity) {
        Assert.isTrue(productId > 0, "상품 ID는 0보다 커야 합니다.");
        Assert.notNull(orderPrice, "주문 가격은 필수입니다.");
        Assert.isTrue(quantity > 0, "주문 수량은 1 이상이어야 합니다.");

        this.productId = productId;
        this.orderPrice = orderPrice;
        this.quantity = quantity;
    }

    public Money getItemAmount() {
        return orderPrice.multiply(quantity);
    }
}
