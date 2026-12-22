package com.example.commerce.application.domain.order;

import com.example.commerce.application.domain.order.exception.OrderStatusNotAllowedException;
import com.example.commerce.application.domain.shared.Money;
import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.jdbc.core.mapping.AggregateReference;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;
import org.springframework.util.Assert;

@Getter
@Table("orders")
public final class Order {
    @Id
    private final Long id;

    private final long memberId;

    /** 항목 ID 오름차순. 아직 저장되지 않은 항목은 입력 순서를 유지한다. */
    @Getter(AccessLevel.NONE)
    @MappedCollection(idColumn = "order_id")
    private final Set<OrderItem> items;

    @Transient
    private final Money totalAmount;

    private OrderStatus status;
    private final Instant orderedAt;

    /** 낙관적 잠금 버전. 저장소가 변경을 저장할 때 읽은 버전과 비교하고 1 올린다. */
    private final long version;

    private Order(
            Long id, long memberId, Collection<OrderItem> items, OrderStatus status, Instant orderedAt, long version) {
        Assert.isTrue(id == null || id > 0, "주문 ID는 0보다 커야 합니다.");
        Assert.isTrue(memberId > 0, "주문자 ID는 0보다 커야 합니다.");
        validateItems(items);
        Assert.notNull(status, "주문 상태는 필수입니다.");
        Assert.notNull(orderedAt, "주문일시는 필수입니다.");
        Assert.isTrue(version >= 0, "주문 버전은 0 이상이어야 합니다.");

        this.id = id;
        this.memberId = memberId;
        this.items = Collections.unmodifiableSequencedSet(items.stream()
                .sorted(Comparator.comparing(OrderItem::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(LinkedHashSet::new, LinkedHashSet::add, LinkedHashSet::addAll));
        this.totalAmount = this.items.stream().map(OrderItem::getItemAmount).reduce(Money.ZERO, Money::add);
        this.status = status;
        this.orderedAt = orderedAt;
        this.version = version;
    }

    public static Order place(PlaceOrderCommand command, Instant orderedAt) {
        Assert.notNull(command, "주문 명령은 필수입니다.");
        validateItems(command.items());

        var items = command.items().stream()
                .map(item -> new OrderItem(
                        null, AggregateReference.to(item.productId()), item.orderPrice(), item.quantity()))
                .toList();

        return new Order(null, command.memberId(), items, OrderStatus.ORDERED, orderedAt, 0);
    }

    /** 주문 완료 상태에서만 발송할 수 있다. 배송 중 상태로 바꾼다. */
    public void ship() {
        if (status != OrderStatus.ORDERED) {
            throw new OrderStatusNotAllowedException();
        }

        status = OrderStatus.SHIPPING;
    }

    /** 배송 중 상태에서만 배송 완료할 수 있다. 배송 완료 상태로 바꾼다. */
    public void deliver() {
        if (status != OrderStatus.SHIPPING) {
            throw new OrderStatusNotAllowedException();
        }

        status = OrderStatus.DELIVERED;
    }

    /** 주문 완료 상태에서만 취소할 수 있다. 취소 상태로 바꾼다. 재고 복원은 상품 애그리거트가 맡는다. */
    public void cancel() {
        if (status != OrderStatus.ORDERED) {
            throw new OrderStatusNotAllowedException();
        }

        status = OrderStatus.CANCELED;
    }

    public List<OrderItem> getItems() {
        return List.copyOf(items);
    }

    private Order withId(Long id) {
        return new Order(id, memberId, items, status, orderedAt, version);
    }

    private static void validateItems(Collection<?> items) {
        Assert.notEmpty(items, "주문항목은 한 개 이상이어야 합니다.");
        Assert.noNullElements(items, "주문항목은 필수입니다.");
    }
}
