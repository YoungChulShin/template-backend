package com.example.commerce.application.service.order;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderSearch;
import com.example.commerce.application.domain.order.OrderSummary;
import com.example.commerce.application.domain.order.exception.OrderNotFoundException;
import com.example.commerce.application.domain.user.User;
import com.example.commerce.application.port.in.order.OrderFinder;
import com.example.commerce.application.port.out.order.OrderRepository;
import com.example.commerce.application.support.page.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrderQueryService implements OrderFinder {
    private final OrderRepository orderRepository;

    @Override
    @Transactional(readOnly = true)
    public Order find(long orderId) {
        return orderRepository.findById(orderId).orElseThrow(OrderNotFoundException::new);
    }

    @Override
    @Transactional(readOnly = true)
    public Order find(User user, long orderId) {
        return orderRepository
                .findById(orderId)
                .filter(order -> order.getMemberId() == user.id())
                .orElseThrow(OrderNotFoundException::new);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<OrderSummary> findAll(User user, OrderSearch search) {
        return orderRepository.findAll(user.id(), search);
    }
}
