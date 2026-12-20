package com.example.commerce.adapter.out.jdbc.order;

import com.example.commerce.adapter.out.jdbc.StoredMoney;
import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.port.out.order.OrderRepository;
import java.util.Optional;
import org.springframework.util.Assert;

class OrderJdbcAdapter implements OrderRepository {
    private final OrderJdbcRepository repository;

    OrderJdbcAdapter(OrderJdbcRepository repository) {
        this.repository = repository;
    }

    @Override
    public Order save(Order order) {
        Assert.isNull(order.getId(), "신규 주문만 저장할 수 있습니다.");
        order.getItems().forEach(item -> StoredMoney.requireStorable(item.getOrderPrice(), "주문 가격"));

        var saved = repository.save(order);

        return repository.findById(saved.getId()).orElseThrow();
    }

    @Override
    public Optional<Order> findById(long id) {
        return repository.findById(id);
    }
}
