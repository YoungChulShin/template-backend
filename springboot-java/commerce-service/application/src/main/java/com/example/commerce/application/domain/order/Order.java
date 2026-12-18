package com.example.commerce.application.domain.order;

import com.example.commerce.application.domain.shared.Money;
import java.time.Instant;
import java.util.List;
import lombok.Getter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;
import org.springframework.util.Assert;

@Getter
@Table("orders")
public final class Order {
    @Id
    private final Long id;

    private final long memberId;

    @MappedCollection(idColumn = "order_id", keyColumn = "item_index")
    private final List<OrderItem> items;

    @Transient
    private final Money totalAmount;

    private final OrderStatus status;
    private final Instant orderedAt;

    private Order(Long id, long memberId, List<OrderItem> items, OrderStatus status, Instant orderedAt) {
        Assert.isTrue(id == null || id > 0, "주문 ID는 0보다 커야 합니다.");
        Assert.isTrue(memberId > 0, "주문자 ID는 0보다 커야 합니다.");
        validateItems(items);
        Assert.notNull(status, "주문 상태는 필수입니다.");
        Assert.notNull(orderedAt, "주문일시는 필수입니다.");

        this.id = id;
        this.memberId = memberId;
        this.items = List.copyOf(items);
        this.totalAmount = this.items.stream().map(OrderItem::getItemAmount).reduce(Money.ZERO, Money::add);
        this.status = status;
        this.orderedAt = orderedAt;
    }

    public static Order place(PlaceOrderCommand command, Instant orderedAt) {
        Assert.notNull(command, "주문 명령은 필수입니다.");
        validateItems(command.items());

        var items = command.items().stream()
                .map(item -> new OrderItem(null, item.productId(), item.orderPrice(), item.quantity()))
                .toList();

        return new Order(null, command.memberId(), items, OrderStatus.ORDERED, orderedAt);
    }

    private Order withId(Long id) {
        return new Order(id, memberId, items, status, orderedAt);
    }

    private static void validateItems(List<?> items) {
        Assert.notEmpty(items, "주문항목은 한 개 이상이어야 합니다.");
        Assert.noNullElements(items, "주문항목은 필수입니다.");
    }
}
