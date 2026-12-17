package com.example.commerce.adapter.out.jpa.order;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
class OrderJpaEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private long memberId;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("itemIndex ASC")
    private List<OrderItemJpaEntity> items = new ArrayList<>();

    @Column(nullable = false, length = 9)
    private String status;

    @Column(name = "ordered_at", nullable = false)
    private LocalDateTime orderedAt;

    protected OrderJpaEntity() {}

    OrderJpaEntity(Order order) {
        memberId = order.getMemberId();
        status = order.getStatus().name();
        orderedAt =
                LocalDateTime.ofInstant(order.getOrderedAt(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);

        var orderItems = order.getItems();
        for (int index = 0; index < orderItems.size(); index++) {
            items.add(new OrderItemJpaEntity(this, index, orderItems.get(index)));
        }
    }

    Order toDomain() {
        var storedItems = items.stream().map(OrderItemJpaEntity::toStoredItem).toList();

        return Order.of(id, memberId, storedItems, OrderStatus.valueOf(status), orderedAt.toInstant(ZoneOffset.UTC));
    }
}
