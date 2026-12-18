package com.example.commerce.application.domain.order;

import com.example.commerce.application.domain.shared.Money;
import lombok.Getter;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;
import org.springframework.util.Assert;

@Getter
@Table("order_items")
public final class OrderItem {
    @Id
    private final Long id;

    private final long productId;
    private final Money orderPrice;
    private final int quantity;

    OrderItem(Long id, long productId, Money orderPrice, int quantity) {
        Assert.isTrue(id == null || id > 0, "주문항목 ID는 0보다 커야 합니다.");
        Assert.isTrue(productId > 0, "상품 ID는 0보다 커야 합니다.");
        Assert.notNull(orderPrice, "주문 가격은 필수입니다.");
        Assert.isTrue(quantity > 0, "주문 수량은 1 이상이어야 합니다.");

        this.id = id;
        this.productId = productId;
        this.orderPrice = orderPrice;
        this.quantity = quantity;
    }

    private OrderItem withId(Long id) {
        return new OrderItem(id, productId, orderPrice, quantity);
    }

    public Money getItemAmount() {
        return orderPrice.multiply(quantity);
    }
}
