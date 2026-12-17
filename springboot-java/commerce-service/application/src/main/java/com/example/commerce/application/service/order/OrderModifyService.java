package com.example.commerce.application.service.order;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderMemberNotFoundException;
import com.example.commerce.application.domain.order.PlaceOrderCommand;
import com.example.commerce.application.domain.order.event.OrderPlaced;
import com.example.commerce.application.port.in.order.OrderPlacementCommand;
import com.example.commerce.application.port.in.order.OrderPlacer;
import com.example.commerce.application.port.in.product.ProductFinder;
import com.example.commerce.application.port.out.member.OrderMemberRepository;
import com.example.commerce.application.port.out.order.OrderRepository;
import com.example.commerce.application.port.out.product.ProductRepository;
import com.example.commerce.application.port.out.product.ProductSnapshot;
import com.example.commerce.application.service.support.TransactionRunner;
import java.time.Clock;
import java.util.ArrayList;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

@Service
@RequiredArgsConstructor
public class OrderModifyService implements OrderPlacer {
    private final OrderMemberRepository orderMemberRepository;
    private final ProductFinder productFinder;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final TransactionRunner transactionRunner;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Override
    public Order place(OrderPlacementCommand command) {
        Assert.notNull(command, "주문 명령은 필수입니다.");

        var phoneNumber = orderMemberRepository
                .findPhoneNumber(command.memberId())
                .orElseThrow(OrderMemberNotFoundException::new);

        return transactionRunner.run(() -> placeAndReserveStock(command, phoneNumber));
    }

    private Order placeAndReserveStock(OrderPlacementCommand command, String phoneNumber) {
        var products = new TreeMap<Long, ProductSnapshot>();
        var orderItems = new ArrayList<PlaceOrderCommand.Item>();
        for (var item : command.items()) {
            var snapshot = products.computeIfAbsent(item.productId(), productFinder::findForChange);
            var product = snapshot.product();
            product.decreaseStock(item.quantity());

            orderItems.add(new PlaceOrderCommand.Item(product.getId(), product.getPrice(), item.quantity()));
        }

        var order = Order.place(new PlaceOrderCommand(command.memberId(), orderItems), clock.instant());
        products.values().forEach(productRepository::update);

        var saved = orderRepository.save(order);
        var orderPlaced = new OrderPlaced(saved.getId(), saved.getMemberId(), saved.getOrderedAt());
        events.publishEvent(new OrderPlacedNotification(this, orderPlaced, phoneNumber));

        return saved;
    }
}
