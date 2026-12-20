package com.example.commerce.application.service.order;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderNotFoundException;
import com.example.commerce.application.port.in.order.OrderFinder;
import com.example.commerce.application.port.out.order.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrderQueryService implements OrderFinder {
    private final OrderRepository orderRepository;

    @Override
    @Transactional(readOnly = true)
    public Order find(long orderId, long memberId) {
        return orderRepository
                .findById(orderId)
                .filter(order -> order.getMemberId() == memberId)
                .orElseThrow(OrderNotFoundException::new);
    }
}
