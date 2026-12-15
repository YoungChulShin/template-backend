package com.example.commerce.application.domain.order;

import com.example.commerce.application.domain.shared.Money;
import java.time.Instant;
import java.util.List;
import lombok.Getter;
import org.springframework.util.Assert;

@Getter
public final class Order {
    private final long memberId;
    private final List<OrderItem> items;
    private final Money totalAmount;
    private final OrderStatus status;
    private final Instant orderedAt;

    private Order(long memberId, List<OrderItem> items, Instant orderedAt) {
        this.memberId = memberId;
        this.items = items;
        this.totalAmount = items.stream().map(OrderItem::getItemAmount).reduce(Money.ZERO, Money::add);
        this.status = OrderStatus.ORDERED;
        this.orderedAt = orderedAt;
    }

    public static Order place(PlaceOrderCommand command, Instant orderedAt) {
        Assert.notNull(command, "주문 명령은 필수입니다.");
        Assert.isTrue(command.memberId() > 0, "주문자 ID는 0보다 커야 합니다.");
        Assert.notEmpty(command.items(), "주문항목은 한 개 이상이어야 합니다.");
        Assert.noNullElements(command.items(), "주문항목은 필수입니다.");
        Assert.notNull(orderedAt, "주문일시는 필수입니다.");

        var orderItems = command.items().stream()
                .map(item -> new OrderItem(item.productId(), item.orderPrice(), item.quantity()))
                .toList();

        return new Order(command.memberId(), orderItems, orderedAt);
    }
}
