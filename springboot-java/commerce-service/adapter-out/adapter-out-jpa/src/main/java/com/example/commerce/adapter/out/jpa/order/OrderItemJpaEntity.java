package com.example.commerce.adapter.out.jpa.order;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderItem;
import com.example.commerce.application.domain.shared.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import org.springframework.util.Assert;

@Entity
@Table(name = "order_items")
class OrderItemJpaEntity {
    private static final int PRICE_PRECISION = 19;
    private static final int PRICE_SCALE = 2;
    private static final BigDecimal PRICE_UPPER_BOUND = BigDecimal.TEN.pow(PRICE_PRECISION - PRICE_SCALE);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private OrderJpaEntity order;

    @Column(name = "item_index", nullable = false)
    private int itemIndex;

    @Column(name = "product_id", nullable = false)
    private long productId;

    @Column(name = "order_price", nullable = false, precision = PRICE_PRECISION, scale = PRICE_SCALE)
    private BigDecimal orderPrice;

    @Column(nullable = false)
    private int quantity;

    protected OrderItemJpaEntity() {}

    OrderItemJpaEntity(OrderJpaEntity order, int itemIndex, OrderItem item) {
        var amount = item.getOrderPrice().getAmount();
        Assert.isTrue(amount.compareTo(PRICE_UPPER_BOUND) < 0, "주문 가격이 저장 가능한 최대 금액을 초과했습니다.");
        Assert.isTrue(amount.stripTrailingZeros().scale() <= PRICE_SCALE, "주문 가격은 소수 둘째 자리까지 저장할 수 있습니다.");

        this.order = order;
        this.itemIndex = itemIndex;
        productId = item.getProductId();
        orderPrice = amount.setScale(PRICE_SCALE);
        quantity = item.getQuantity();
    }

    Order.StoredItem toStoredItem() {
        return new Order.StoredItem(id, productId, Money.of(orderPrice), quantity);
    }
}
