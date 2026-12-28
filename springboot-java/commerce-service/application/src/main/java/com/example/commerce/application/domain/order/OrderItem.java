package com.example.commerce.application.domain.order;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.shared.Money;
import lombok.AccessLevel;
import lombok.Getter;
import org.springframework.data.annotation.Id;
import org.springframework.data.jdbc.core.mapping.AggregateReference;
import org.springframework.data.relational.core.mapping.Table;
import org.springframework.util.Assert;

@Getter
@Table("order_items")
public final class OrderItem {
    @Id
    private final Long id;

    /** 상품 애그리거트를 ID로만 참조한다. 필드 이름이 컬럼 이름(product_id)을 정한다. */
    @Getter(AccessLevel.NONE)
    private final AggregateReference<Product, Long> productId;

    private final String productName;
    private final Money orderPrice;
    private final int quantity;

    OrderItem(
            Long id, AggregateReference<Product, Long> productId, String productName, Money orderPrice, int quantity) {
        Assert.isTrue(id == null || id > 0, "주문항목 ID는 0보다 커야 합니다.");
        Assert.notNull(productId, "상품 참조는 필수입니다.");
        Assert.isTrue(productId.getId() != null && productId.getId() > 0, "상품 ID는 0보다 커야 합니다.");
        Assert.notNull(productName, "상품 이름은 필수입니다.");
        Assert.notNull(orderPrice, "주문 가격은 필수입니다.");
        Assert.isTrue(quantity > 0, "주문 수량은 1 이상이어야 합니다.");

        this.id = id;
        this.productId = productId;
        this.productName = productName;
        this.orderPrice = orderPrice;
        this.quantity = quantity;
    }

    private OrderItem withId(Long id) {
        return new OrderItem(id, productId, productName, orderPrice, quantity);
    }

    /** 참조 타입은 애그리거트 안에만 두고, 밖에는 상품 ID 값만 내보낸다. */
    public long getProductId() {
        return productId.getId();
    }

    public Money getItemAmount() {
        return orderPrice.multiply(quantity);
    }
}
