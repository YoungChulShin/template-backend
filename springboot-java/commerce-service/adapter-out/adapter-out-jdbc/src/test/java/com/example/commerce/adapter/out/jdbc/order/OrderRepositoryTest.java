package com.example.commerce.adapter.out.jdbc.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.tuple;

import com.example.commerce.adapter.out.jdbc.config.auditing.JdbcAuditingConfiguration;
import com.example.commerce.adapter.out.jdbc.product.ProductJdbcConfiguration;
import com.example.commerce.adapter.out.jdbc.support.conversion.JdbcConversionsConfiguration;
import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderItem;
import com.example.commerce.application.domain.order.OrderSearch;
import com.example.commerce.application.domain.order.OrderStatus;
import com.example.commerce.application.domain.order.OrderSummary;
import com.example.commerce.application.domain.order.PlaceOrderCommand;
import com.example.commerce.application.domain.order.exception.OrderConcurrentModificationException;
import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.RegisterProductCommand;
import com.example.commerce.application.domain.shared.Money;
import com.example.commerce.application.port.out.order.OrderRepository;
import com.example.commerce.application.port.out.product.ProductRepository;
import com.example.commerce.testsupport.MySqlContainerTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJdbcTest
@ContextConfiguration(
        classes = {
            JdbcAuditingConfiguration.class,
            JdbcConversionsConfiguration.class,
            ProductJdbcConfiguration.class,
            OrderJdbcConfiguration.class
        })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@DisplayName("주문 저장 포트")
class OrderRepositoryTest extends MySqlContainerTest {
    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderJdbcRepository orderJdbcRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("주문을 저장하면 ID가 발급되고 주문항목을 ID 순으로 주문 가격 및 총액과 함께 다시 읽을 수 있다")
    void savesAndReloadsOrder() {
        var first = productRepository.save(Product.register(new RegisterProductCommand("텀블러", Money.ZERO, 5)));
        var second = productRepository.save(Product.register(new RegisterProductCommand("컵", Money.ZERO, 5)));
        var firstPrice = Money.of(new BigDecimal("12500.50"));
        var secondPrice = Money.of(new BigDecimal("300.20"));
        var command = new PlaceOrderCommand(
                42L,
                List.of(
                        new PlaceOrderCommand.Item(second.getId(), "컵", secondPrice, 3),
                        new PlaceOrderCommand.Item(first.getId(), "텀블러", firstPrice, 2)));
        var orderedAt = Instant.parse("2026-12-17T09:30:00.123456789Z");
        var order = Order.place(command, orderedAt);

        var saved = orderRepository.save(order);

        assertThat(saved.getId()).isPositive();
        assertThat(saved.getItems()).allSatisfy(item -> assertThat(item.getId()).isPositive());
        var savedItemIds = saved.getItems().stream().map(OrderItem::getId).toList();
        assertThat(savedItemIds).doesNotHaveDuplicates();
        var reloaded = orderRepository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getId()).isEqualTo(saved.getId());
        assertThat(reloaded.getMemberId()).isEqualTo(42L);
        assertThat(reloaded.getStatus()).isEqualTo(OrderStatus.ORDERED);
        assertThat(reloaded.getVersion()).isZero();
        assertThat(reloaded.getOrderedAt()).isEqualTo(Instant.parse("2026-12-17T09:30:00.123456Z"));
        assertThat(reloaded.getItems()).extracting(OrderItem::getId).containsExactlyElementsOf(savedItemIds);
        assertThat(savedItemIds).isSorted();
        assertThat(reloaded.getItems())
                .extracting(
                        OrderItem::getProductId,
                        OrderItem::getProductName,
                        OrderItem::getOrderPrice,
                        OrderItem::getQuantity)
                .containsExactly(
                        tuple(second.getId(), "컵", secondPrice, 3), tuple(first.getId(), "텀블러", firstPrice, 2));
        assertThat(reloaded.getTotalAmount()).isEqualTo(Money.of(new BigDecimal("25901.60")));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("주문일시는 UTC 기준 마이크로초까지 DATETIME 컬럼에 저장된다")
    void storesOrderedAtAsUtc() {
        var product = productRepository.save(Product.register(new RegisterProductCommand("텀블러", Money.ZERO, 5)));
        var command =
                new PlaceOrderCommand(42L, List.of(new PlaceOrderCommand.Item(product.getId(), "텀블러", Money.ZERO, 1)));
        var saved = orderRepository.save(Order.place(command, Instant.parse("2026-12-17T09:30:00.123456789Z")));

        var stored = jdbcClient
                .sql("SELECT ordered_at FROM orders WHERE id = ?")
                .param(saved.getId())
                .query(LocalDateTime.class)
                .single();

        assertThat(stored).isEqualTo(LocalDateTime.of(2026, 12, 17, 9, 30, 0, 123_456_000));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("한 주문에 같은 상품을 같은 수량으로 두 번 담아도 두 항목으로 저장한다")
    void keepsIdenticalItems() {
        var item = new PlaceOrderCommand.Item(saveProduct(), "텀블러", Money.ZERO, 1);
        var order = Order.place(new PlaceOrderCommand(42L, List.of(item, item)), Instant.parse("2026-12-17T09:30:00Z"));

        var saved = orderRepository.save(order);

        assertThat(saved.getItems()).hasSize(2);
    }

    @Test
    @DisplayName("주문항목은 순서 컬럼 없이 저장한다")
    void storesOrderItemsWithoutIndexColumn() {
        var columns = jdbcClient.sql("""
                        SELECT column_name FROM information_schema.columns
                        WHERE table_schema = DATABASE() AND table_name = 'order_items'
                        """).query(String.class).list();

        assertThat(columns).isNotEmpty().doesNotContain("item_index");
    }

    @Test
    @DisplayName("존재하지 않는 주문을 조회하면 빈 결과를 반환한다")
    void returnsEmptyForMissingOrder() {
        assertThat(orderRepository.findById(Long.MAX_VALUE)).isEmpty();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("존재하지 않는 상품을 참조하는 항목을 저장할 수 없으면 주문도 저장하지 않는다")
    void rollsBackOrderWhenItemCannotBeSaved() {
        var command =
                new PlaceOrderCommand(42L, List.of(new PlaceOrderCommand.Item(Long.MAX_VALUE, "텀블러", Money.ZERO, 1)));
        var order = Order.place(command, Instant.parse("2026-12-17T09:30:00Z"));
        var countBefore = orderJdbcRepository.count();

        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> orderRepository.save(order));
        assertThat(orderJdbcRepository.count()).isEqualTo(countBefore);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("주문 목록은 주문자의 주문 요약만 최신순으로 나누어 반환하고 전체 건수를 함께 반환한다")
    void findsMemberOrderSummariesNewestFirst() {
        var productId = saveProduct();
        var first = placeOrder(1001L, productId);
        var second = placeOrder(1001L, productId);
        var third = placeOrder(1001L, productId);
        placeOrder(1002L, productId);

        var firstPage = orderRepository.findAll(1001L, new OrderSearch(Optional.empty(), 0, 2));
        var secondPage = orderRepository.findAll(1001L, new OrderSearch(Optional.empty(), 1, 2));

        assertThat(firstPage.items()).extracting(OrderSummary::orderId).containsExactly(third, second);
        assertThat(secondPage.items()).extracting(OrderSummary::orderId).containsExactly(first);
        assertThat(firstPage.totalElements()).isEqualTo(3);
        assertThat(secondPage.totalElements()).isEqualTo(3);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("주문 요약의 상태, 총액, 주문일시는 같은 주문을 애그리거트로 읽은 값과 같다")
    void summaryMatchesAggregate() {
        var first = saveProduct();
        var second = saveProduct();
        var command = new PlaceOrderCommand(
                1004L,
                List.of(
                        new PlaceOrderCommand.Item(first, "텀블러", Money.of(new BigDecimal("12500.50")), 2),
                        new PlaceOrderCommand.Item(second, "텀블러", Money.of(new BigDecimal("300.25")), 3)));
        var saved = orderRepository.save(Order.place(command, Instant.parse("2026-12-20T01:23:45.123456789Z")));

        var summary = orderRepository
                .findAll(1004L, new OrderSearch(Optional.empty(), 0, 20))
                .items()
                .getFirst();

        var order = orderRepository.findById(saved.getId()).orElseThrow();
        assertThat(summary)
                .isEqualTo(new OrderSummary(
                        order.getId(),
                        order.getMemberId(),
                        order.getStatus(),
                        order.getTotalAmount(),
                        order.getOrderedAt()));
        assertThat(summary.totalAmount()).isEqualTo(Money.of(new BigDecimal("25901.75")));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("주문 상태를 지정하면 주문자의 해당 상태 주문만 반환하고 전체 건수도 그 상태 기준으로 센다")
    void filtersMemberOrdersByStatus() {
        var productId = saveProduct();
        var ordered = placeOrder(1003L, productId);
        var canceled = placeOrder(1003L, productId);
        jdbcClient
                .sql("UPDATE orders SET status = 'CANCELED' WHERE id = ?")
                .param(canceled)
                .update();

        var result = orderRepository.findAll(1003L, new OrderSearch(Optional.of(OrderStatus.CANCELED), 0, 20));

        assertThat(result.items())
                .extracting(OrderSummary::orderId)
                .containsExactly(canceled)
                .doesNotContain(ordered);
        assertThat(result.items()).extracting(OrderSummary::status).containsExactly(OrderStatus.CANCELED);
        assertThat(result.totalElements()).isEqualTo(1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("주문 변경을 저장하면 상태가 바뀌고 버전이 1 오르며 주문항목은 다시 저장하지 않는다")
    void updatesOrderAndIncrementsVersion() {
        var orderId = placeOrder(1005L, saveProduct());
        var order = orderRepository.findById(orderId).orElseThrow();
        var itemIds = order.getItems().stream().map(OrderItem::getId).toList();

        assertThat(order.getUpdatedAt()).isEqualTo(order.getCreatedAt());

        order.ship();
        var before = Instant.now().truncatedTo(ChronoUnit.MICROS);
        orderRepository.update(order);
        var after = Instant.now();

        var storedUpdatedAt = jdbcClient
                .sql("SELECT updated_at FROM orders WHERE id = ?")
                .param(orderId)
                .query(LocalDateTime.class)
                .single();
        assertThat(storedUpdatedAt.toInstant(ZoneOffset.UTC)).isBetween(before, after);
        var reloaded = orderRepository.findById(orderId).orElseThrow();
        assertThat(order.getVersion()).isZero();
        assertThat(reloaded.getStatus()).isEqualTo(OrderStatus.SHIPPING);
        assertThat(reloaded.getVersion()).isEqualTo(1);
        assertThat(reloaded.getCreatedAt()).isEqualTo(order.getCreatedAt());
        assertThat(reloaded.getUpdatedAt()).isAfter(order.getUpdatedAt());
        assertThat(reloaded.getItems()).extracting(OrderItem::getId).containsExactlyElementsOf(itemIds);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("조회 이후 다른 요청이 먼저 변경한 주문은 저장하지 않고 동시 변경 오류를 반환한다")
    void rejectsStaleOrder() {
        var orderId = placeOrder(1006L, saveProduct());
        var first = orderRepository.findById(orderId).orElseThrow();
        var stale = orderRepository.findById(orderId).orElseThrow();
        first.ship();
        orderRepository.update(first);

        stale.ship();

        assertThatExceptionOfType(OrderConcurrentModificationException.class)
                .isThrownBy(() -> orderRepository.update(stale));
        assertThat(orderRepository.findById(orderId).orElseThrow().getVersion()).isEqualTo(1);
    }

    private long saveProduct() {
        return productRepository
                .save(Product.register(new RegisterProductCommand("텀블러", Money.ZERO, 5)))
                .getId();
    }

    private long placeOrder(long memberId, long productId) {
        var price = Money.of(new BigDecimal("1000.00"));
        var command = new PlaceOrderCommand(memberId, List.of(new PlaceOrderCommand.Item(productId, "텀블러", price, 2)));

        return orderRepository
                .save(Order.place(command, Instant.parse("2026-12-20T00:00:00Z")))
                .getId();
    }
}
