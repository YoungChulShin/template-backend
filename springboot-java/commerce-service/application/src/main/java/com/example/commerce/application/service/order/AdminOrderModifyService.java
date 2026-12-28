package com.example.commerce.application.service.order;

import com.example.commerce.application.domain.order.AdminOrderSearch;
import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderSummary;
import com.example.commerce.application.domain.order.event.OrderShipped;
import com.example.commerce.application.domain.order.exception.OrderNotFoundException;
import com.example.commerce.application.port.in.order.AdminOrderManager;
import com.example.commerce.application.port.out.order.OrderRepository;
import com.example.commerce.application.support.page.Slice;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminOrderModifyService implements AdminOrderManager {
    private final OrderRepository orderRepository;
    private final ApplicationEventPublisher events;

    @Override
    @Transactional(readOnly = true)
    public Order find(long orderId) {
        return orderRepository.findById(orderId).orElseThrow(OrderNotFoundException::new);
    }

    @Override
    @Transactional(readOnly = true)
    public Slice<OrderSummary> findAll(AdminOrderSearch search) {
        return orderRepository.findAll(search);
    }

    @Override
    @Transactional
    public void ship(long orderId) {
        var order = find(orderId);

        order.ship();

        orderRepository.update(order);

        events.publishEvent(new OrderShipped(orderId, order.getMemberId()));
    }

    @Override
    @Transactional
    public void deliver(long orderId) {
        var order = find(orderId);

        order.deliver();

        orderRepository.update(order);
    }
}
