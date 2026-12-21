package com.example.commerce.application.service.order;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderMemberNotFoundException;
import com.example.commerce.application.domain.order.PlaceOrderCommand;
import com.example.commerce.application.domain.order.event.OrderPlaced;
import com.example.commerce.application.domain.order.event.OrderShipped;
import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.port.in.order.OrderFinder;
import com.example.commerce.application.port.in.order.OrderManager;
import com.example.commerce.application.port.in.order.OrderPlacementCommand;
import com.example.commerce.application.port.in.order.OrderPlacer;
import com.example.commerce.application.port.in.product.ProductFinder;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.application.port.out.order.OrderRepository;
import com.example.commerce.application.port.out.product.ProductRepository;
import com.example.commerce.application.service.support.TransactionRunner;
import java.time.Clock;
import java.util.ArrayList;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

@Service
@RequiredArgsConstructor
public class OrderModifyService implements OrderPlacer, OrderManager {
    private final MemberClient memberClient;
    private final ProductFinder productFinder;
    private final OrderFinder orderFinder;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final TransactionRunner transactionRunner;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Override
    public Order place(OrderPlacementCommand command) {
        Assert.notNull(command, "주문 명령은 필수입니다.");

        var member = memberClient.find(command.memberId()).orElseThrow(OrderMemberNotFoundException::new);

        return transactionRunner.run(() -> placeAndReserveStock(command, member.phoneNumber()));
    }

    private Order placeAndReserveStock(OrderPlacementCommand command, String phoneNumber) {
        var products = new TreeMap<Long, Product>();
        var orderItems = new ArrayList<PlaceOrderCommand.Item>();
        for (var item : command.items()) {
            var product = products.computeIfAbsent(item.productId(), productFinder::find);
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

    @Override
    @Transactional
    public void ship(long orderId) {
        var order = orderFinder.find(orderId);

        order.ship();

        orderRepository.update(order);

        events.publishEvent(new OrderShipped(orderId, order.getMemberId(), clock.instant()));
    }

    @Override
    @Transactional
    public void deliver(long orderId) {
        var order = orderFinder.find(orderId);

        order.deliver();

        orderRepository.update(order);
    }
}
