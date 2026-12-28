package com.example.commerce.application.service.order;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.PlaceOrderCommand;
import com.example.commerce.application.domain.order.event.OrderCanceled;
import com.example.commerce.application.domain.order.event.OrderPlaced;
import com.example.commerce.application.domain.order.event.OrderShipped;
import com.example.commerce.application.domain.order.exception.OrderMemberNotFoundException;
import com.example.commerce.application.domain.order.exception.OrderRequestDuplicatedException;
import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.exception.ProductNotFoundException;
import com.example.commerce.application.domain.user.User;
import com.example.commerce.application.port.in.order.OrderCanceler;
import com.example.commerce.application.port.in.order.OrderFinder;
import com.example.commerce.application.port.in.order.OrderManager;
import com.example.commerce.application.port.in.order.OrderPlacementCommand;
import com.example.commerce.application.port.in.order.OrderPlacer;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.application.port.out.order.OrderIdempotencyStore;
import com.example.commerce.application.port.out.order.OrderRepository;
import com.example.commerce.application.port.out.product.ProductRepository;
import com.example.commerce.application.support.transaction.TransactionRunner;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongFunction;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

@Service
@RequiredArgsConstructor
public class OrderModifyService implements OrderPlacer, OrderManager, OrderCanceler {
    private final MemberClient memberClient;
    private final OrderFinder orderFinder;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final OrderIdempotencyStore idempotencyStore;
    private final TransactionRunner transactionRunner;
    private final ApplicationEventPublisher events;

    @Override
    public Order place(User user, String idempotencyKey, OrderPlacementCommand command) {
        Assert.hasText(idempotencyKey, "주문 요청 키는 필수입니다.");
        Assert.notNull(command, "주문 명령은 필수입니다.");

        if (!idempotencyStore.store(user.id(), idempotencyKey)) {
            throw new OrderRequestDuplicatedException();
        }

        var committing = new AtomicBoolean();
        try {
            return placeNewOrder(user, command, committing);
        } catch (RuntimeException exception) {
            // 커밋하다 실패하면 주문이 저장됐을 수 있다. 키를 지우면 같은 키로 두 번 주문된다.
            if (!committing.get()) {
                idempotencyStore.remove(user.id(), idempotencyKey);
            }
            throw exception;
        }
    }

    private Order placeNewOrder(User user, OrderPlacementCommand command, AtomicBoolean committing) {
        if (memberClient.find(user.id()).isEmpty()) {
            throw new OrderMemberNotFoundException();
        }

        return transactionRunner.run(() -> {
            var order = placeAndReserveStock(user.id(), command);
            committing.set(true);

            return order;
        });
    }

    private Order placeAndReserveStock(long memberId, OrderPlacementCommand command) {
        var products = findProductsForUpdate(
                command.items().stream()
                        .map(OrderPlacementCommand.Item::productId)
                        .toList(),
                productRepository::findByIdForUpdate);
        var orderItems = new ArrayList<PlaceOrderCommand.Item>();
        for (var item : command.items()) {
            var product = findIn(products, item.productId());
            product.decreaseStock(item.quantity());

            orderItems.add(new PlaceOrderCommand.Item(product.getId(), product.getPrice(), item.quantity()));
        }

        var order = Order.place(new PlaceOrderCommand(memberId, orderItems), Instant.now());
        products.values().forEach(productRepository::update);

        var saved = orderRepository.save(order);

        events.publishEvent(new OrderPlaced(saved.getId(), saved.getMemberId(), saved.getOrderedAt()));

        return saved;
    }

    @Override
    @Transactional
    public void ship(long orderId) {
        var order = orderFinder.find(orderId);

        order.ship();

        orderRepository.update(order);

        events.publishEvent(new OrderShipped(orderId, order.getMemberId()));
    }

    @Override
    @Transactional
    public void deliver(long orderId) {
        var order = orderFinder.find(orderId);

        order.deliver();

        orderRepository.update(order);
    }

    @Override
    @Transactional
    public void cancel(User user, long orderId) {
        var order = orderFinder.find(user, orderId);

        order.cancel();

        // 같은 주문을 동시에 취소하면 버전 검사에서 한 요청만 통과하므로, 재고는 한 번만 복원된다.
        orderRepository.update(order);

        restoreStock(order);

        events.publishEvent(new OrderCanceled(orderId, order.getMemberId()));
    }

    /** 같은 상품의 항목은 합쳐서, 주문하기와 같은 상품 ID 순서로 복원한다. 주문한 뒤 삭제된 상품도 복원한다. */
    private void restoreStock(Order order) {
        var quantities = new TreeMap<Long, Integer>();
        order.getItems().forEach(item -> quantities.merge(item.getProductId(), item.getQuantity(), Integer::sum));

        var products = findProductsForUpdate(quantities.keySet(), productRepository::findByIdForUpdateIncludingDeleted);
        quantities.forEach((productId, quantity) -> {
            var product = findIn(products, productId);
            product.increaseStock(quantity);

            productRepository.update(product);
        });
    }

    /** 여러 주문이 같은 상품들을 서로 다른 순서로 잠가 교착에 빠지지 않도록 상품 ID 순서로 잠근다. */
    private SortedMap<Long, Product> findProductsForUpdate(
            Collection<Long> productIds, LongFunction<Optional<Product>> findForUpdate) {
        var products = new TreeMap<Long, Product>();
        new TreeSet<>(productIds)
                .forEach(productId ->
                        findForUpdate.apply(productId).ifPresent(product -> products.put(productId, product)));

        return products;
    }

    private static Product findIn(SortedMap<Long, Product> products, long productId) {
        return Optional.ofNullable(products.get(productId)).orElseThrow(ProductNotFoundException::new);
    }
}
