package com.example.commerce.application.domain.order;

import com.example.commerce.application.domain.shared.Money;
import java.time.Instant;
import java.util.List;
import lombok.Getter;
import org.springframework.util.Assert;

@Getter
public final class Order {
    private final Long id;
    private final long memberId;
    private final List<OrderItem> items;
    private final Money totalAmount;
    private final OrderStatus status;
    private final Instant orderedAt;

    private Order(Long id, long memberId, List<OrderItem> items, OrderStatus status, Instant orderedAt) {
        Assert.isTrue(memberId > 0, "주문자 ID는 0보다 커야 합니다.");
        Assert.notNull(status, "주문 상태는 필수입니다.");
        Assert.notNull(orderedAt, "주문일시는 필수입니다.");

        this.id = id;
        this.memberId = memberId;
        this.items = items;
        this.totalAmount = items.stream().map(OrderItem::getItemAmount).reduce(Money.ZERO, Money::add);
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

    public static Order of(long id, long memberId, List<StoredItem> items, OrderStatus status, Instant orderedAt) {
        Assert.isTrue(id > 0, "주문 ID는 0보다 커야 합니다.");
        validateItems(items);

        var orderItems = items.stream()
                .map(item -> OrderItem.of(item.id(), item.productId(), item.orderPrice(), item.quantity()))
                .toList();

        return new Order(id, memberId, orderItems, status, orderedAt);
    }

    private static void validateItems(List<?> items) {
        Assert.notEmpty(items, "주문항목은 한 개 이상이어야 합니다.");
        Assert.noNullElements(items, "주문항목은 필수입니다.");
    }

    public record StoredItem(long id, long productId, Money orderPrice, int quantity) {}
}
