package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderMemberNotFoundException;
import com.example.commerce.application.domain.product.InsufficientStockException;
import com.example.commerce.application.domain.product.ProductConcurrentModificationException;
import com.example.commerce.application.port.in.order.OrderPlacementCommand;
import com.example.commerce.application.port.in.order.OrderPlacer;
import com.example.commerce.application.port.out.notification.OrderNotificationSender;
import com.example.commerce.application.port.out.order.OrderRepository;
import com.example.commerce.bootstrap.api.testsupport.ProductHttpIntegrationTest;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Import(OrderPlacerIntegrationTest.TestAdapters.class)
@DisplayName("주문하기 통합 테스트")
class OrderPlacerIntegrationTest extends ProductHttpIntegrationTest {
    private static final HttpServer memberServer = startMemberServer();

    @Autowired
    private OrderPlacer orderPlacer;

    @Autowired
    private RecordingNotifications notifications;

    @Autowired
    @Qualifier("orderRepository")
    private OrderRepository orders;

    @DynamicPropertySource
    static void configureMemberUrl(DynamicPropertyRegistry properties) {
        properties.add(
                "commerce.member-service.base-url",
                () -> "http://127.0.0.1:" + memberServer.getAddress().getPort());
    }

    @AfterAll
    static void stopMemberServer() {
        memberServer.stop(0);
    }

    @Test
    @DisplayName("주문을 저장하고 동일 상품의 여러 항목을 모두 차감한 뒤 알림을 보낸다")
    void placesOrderAndNotifiesAfterCommit() {
        var productId = registerProduct();
        var command = new OrderPlacementCommand(
                42L,
                List.of(new OrderPlacementCommand.Item(productId, 2), new OrderPlacementCommand.Item(productId, 3)));

        var order = orderPlacer.place(command);

        assertThat(order.getId()).isPositive();
        assertThat(orders.findById(order.getId())).isPresent();
        assertThat(order.getItems()).hasSize(2);
        assertThat(order.getTotalAmount().getAmount()).isEqualByComparingTo("62502.50");
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(15);
        assertThat(notifications.orderIds).contains(order.getId());
    }

    @Test
    @DisplayName("회원이 없으면 재고를 차감하지 않는다")
    void rejectsMissingMember() {
        var productId = registerProduct();

        assertThatExceptionOfType(OrderMemberNotFoundException.class)
                .isThrownBy(() -> orderPlacer.place(command(404L, productId, 1)));
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(20);
    }

    @Test
    @DisplayName("주문을 저장한 뒤 트랜잭션이 실패하면 주문과 재고를 롤백하고 알림을 보내지 않는다")
    void rollsBackStockAndOrderWithoutNotifying() {
        var productId = registerProduct();

        var failure = catchThrowable(() -> orderPlacer.place(command(43L, productId, 3)));

        assertThat(failure).isInstanceOfSatisfying(ForcedOrderFailure.class, exception -> {
            assertThat(orders.findById(exception.orderId)).isEmpty();
            assertThat(notifications.orderIds).doesNotContain(exception.orderId);
        });
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(20);
    }

    @Test
    @DisplayName("동시 주문이 함께 재고를 초과하면 하나만 주문과 알림을 확정한다")
    void concurrentOrdersCannotOversell() throws Exception {
        var productId = registerProduct();
        var start = new CountDownLatch(1);
        var command = command(42L, productId, 15);
        var countBefore = notifications.orderIds.size();

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> attempt(start, command));
            var second = executor.submit(() -> attempt(start, command));
            start.countDown();

            var failures = Stream.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS))
                    .filter(Objects::nonNull)
                    .toList();
            assertThat(failures)
                    .singleElement()
                    .satisfies(failure -> assertThat(failure)
                            .isInstanceOfAny(
                                    InsufficientStockException.class, ProductConcurrentModificationException.class));
        }

        assertThat(readProduct(productId).stockQuantity()).isEqualTo(5);
        assertThat(notifications.orderIds).hasSize(countBefore + 1);
    }

    private Throwable attempt(CountDownLatch start, OrderPlacementCommand command) throws InterruptedException {
        start.await();
        return catchThrowable(() -> orderPlacer.place(command));
    }

    private static OrderPlacementCommand command(long memberId, long productId, int quantity) {
        return new OrderPlacementCommand(memberId, List.of(new OrderPlacementCommand.Item(productId, quantity)));
    }

    private static HttpServer startMemberServer() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/api/v1/members/", OrderPlacerIntegrationTest::respondToMemberLookup);
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException("테스트 회원 서버를 시작할 수 없습니다.", exception);
        }
    }

    private static void respondToMemberLookup(HttpExchange exchange) throws IOException {
        try (exchange) {
            var path = exchange.getRequestURI().getPath();
            if (path.endsWith("/42") || path.endsWith("/43")) {
                var body = "{\"phoneNumber\":\"01012345678\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            } else {
                exchange.sendResponseHeaders(404, -1);
            }
        }
    }

    @TestConfiguration
    static class TestAdapters {
        @Bean
        @Primary
        RecordingNotifications recordingNotifications(
                @Qualifier("orderRepository") OrderRepository orders, PlatformTransactionManager manager) {
            var readCommittedOrder = new TransactionTemplate(manager);
            readCommittedOrder.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            readCommittedOrder.setReadOnly(true);

            return new RecordingNotifications(orders, readCommittedOrder);
        }

        @Bean
        @Primary
        OrderRepository failingOrders(@Qualifier("orderRepository") OrderRepository delegate) {
            return new OrderRepository() {
                @Override
                public Order save(Order order) {
                    var stored = delegate.save(order);
                    if (order.getMemberId() == 43L) {
                        throw new ForcedOrderFailure(stored.getId());
                    }
                    return stored;
                }

                @Override
                public Optional<Order> findById(long id) {
                    return delegate.findById(id);
                }
            };
        }
    }

    static final class RecordingNotifications implements OrderNotificationSender {
        private final OrderRepository orders;
        private final TransactionTemplate readCommittedOrder;
        private final List<Long> orderIds = new CopyOnWriteArrayList<>();

        RecordingNotifications(OrderRepository orders, TransactionTemplate readCommittedOrder) {
            this.orders = orders;
            this.readCommittedOrder = readCommittedOrder;
        }

        @Override
        public void sendOrderPlaced(long orderId, String phoneNumber) {
            assertThat(phoneNumber).isEqualTo("01012345678");
            var committedOrder = readCommittedOrder.execute(status -> orders.findById(orderId));
            assertThat(committedOrder).isPresent();
            orderIds.add(orderId);
        }
    }

    static final class ForcedOrderFailure extends RuntimeException {
        private final long orderId;

        ForcedOrderFailure(long orderId) {
            super("테스트 주문 저장 실패");
            this.orderId = orderId;
        }
    }
}
