package com.example.commerce.adapter.out.jpa.order;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.port.out.order.OrderRepository;
import java.util.Optional;
import org.springframework.util.Assert;

class OrderJpaAdapter implements OrderRepository {
    private final OrderJpaRepository repository;

    OrderJpaAdapter(OrderJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Order save(Order order) {
        Assert.isNull(order.getId(), "신규 주문만 저장할 수 있습니다.");

        return repository.saveAndFlush(new OrderJpaEntity(order)).toDomain();
    }

    @Override
    public Optional<Order> findById(long id) {
        return repository.findById(id).map(OrderJpaEntity::toDomain);
    }
}
