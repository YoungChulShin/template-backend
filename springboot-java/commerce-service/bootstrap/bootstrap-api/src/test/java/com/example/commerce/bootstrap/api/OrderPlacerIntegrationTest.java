package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.event.OrderPlaced;
import com.example.commerce.application.port.in.order.OrderPlacementCommand;
import com.example.commerce.application.port.in.order.OrderPlacer;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.application.port.out.notification.OrderNotificationSender;
import com.example.commerce.application.port.out.order.OrderRepository;
import com.example.commerce.bootstrap.api.testsupport.ProductHttpIntegrationTest;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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
    private RecordingOrderEvents orderEvents;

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
    @DisplayName("주문 API가 201과 주문 ID를 반환하고 동일 상품의 항목을 모두 차감한다")
    void placesOrderAndNotifiesAfterCommit() {
        var productId = registerProduct();

        var response = placeOrder("""
                {"memberId":42,"items":[{"productId":%d,"quantity":2},{"productId":%d,"quantity":3}]}
                """.formatted(productId, productId)).returnResult(PlacedOrderResponse.class);

        assertThat(RestTestClientResponse.from(response))
                .hasStatus(HttpStatus.CREATED)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        var body = response.getResponseBody();
        assertThat(body).isNotNull();
        var order = orders.findById(body.orderId()).orElseThrow();
        assertThat(order.getId()).isPositive();
        assertThat(order.getItems()).hasSize(2);
        assertThat(order.getTotalAmount().getAmount()).isEqualByComparingTo("62502.50");
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(15);
        assertThat(notifications.orderIds).contains(order.getId());
        assertThat(orderEvents.events)
                .contains(new OrderPlaced(order.getId(), order.getMemberId(), order.getOrderedAt()));
    }

    @Test
    @DisplayName("회원이 없으면 404를 반환하고 재고를 차감하지 않는다")
    void rejectsMissingMember() {
        var productId = registerProduct();

        assertProblem(placeOrder(404L, productId, 1), HttpStatus.NOT_FOUND, "ORDER_MEMBER_NOT_FOUND");
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(20);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"items\":[{\"productId\":1,\"quantity\":1}]}",
                "{\"memberId\":42,\"items\":[]}",
                "{\"memberId\":42,\"items\":[null]}",
                "{\"memberId\":42,\"items\":[{\"productId\":0,\"quantity\":1}]}",
                "{\"memberId\":42,\"items\":[{\"productId\":1,\"quantity\":0}]}"
            })
    @DisplayName("잘못된 주문 입력은 400을 반환한다")
    void rejectsInvalidOrder(String request) {
        assertProblem(placeOrder(request), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("존재하지 않는 상품의 주문은 404를 반환한다")
    void rejectsMissingProduct() {
        assertProblem(placeOrder(42L, Long.MAX_VALUE, 1), HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND");
    }

    @Test
    @DisplayName("재고 부족 또는 판매 중지 상품을 주문하면 409를 반환한다")
    void rejectsUnavailableStock() {
        var productId = registerProduct();

        assertProblem(placeOrder(42L, productId, 21), HttpStatus.CONFLICT, "INSUFFICIENT_STOCK");
        var stopped = client.post()
                .uri("/api/v1/products/{productId}/stop-sale", productId)
                .exchange();
        assertThat(RestTestClientResponse.from(stopped)).hasStatus(HttpStatus.NO_CONTENT);
        assertProblem(placeOrder(42L, productId, 1), HttpStatus.CONFLICT, "PRODUCT_NOT_ON_SALE");
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(20);
    }

    @ParameterizedTest
    @ValueSource(longs = {503L, 44L})
    @DisplayName("회원 서비스 조회에 실패하거나 다른 회원이 반환되면 503을 반환하고 재고를 차감하지 않는다")
    void rejectsOrderWhenMemberServiceIsUnavailable(long memberId) {
        var productId = registerProduct();

        assertProblem(
                placeOrder(memberId, productId, 1), HttpStatus.SERVICE_UNAVAILABLE, "ORDER_MEMBER_LOOKUP_UNAVAILABLE");
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(20);
    }

    @Test
    @DisplayName("OpenAPI에 주문하기 입력과 성공·실패 응답을 명시한다")
    void documentsOrderPlacement() {
        var response = client.get().uri("/v3/api-docs").exchange();
        var document =
                assertThat(RestTestClientResponse.from(response)).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/orders'].post";

        document.extractingPath(operation + ".operationId").isEqualTo("placeOrder");
        document.hasPath(operation + ".requestBody.content['application/json'].schema");
        document.hasPath(operation + ".responses['201'].content['application/json'].schema");
        for (var status : List.of("400", "404", "409", "503")) {
            document.hasPath(operation + ".responses['" + status + "'].content['application/problem+json'].schema");
        }
    }

    @Test
    @DisplayName("주문을 저장한 뒤 트랜잭션이 실패하면 주문과 재고를 롤백하고 알림을 보내지 않는다")
    void rollsBackStockAndOrderWithoutNotifying() {
        var productId = registerProduct();

        var failure = catchThrowable(() -> orderPlacer.place(command(43L, productId, 3)));

        assertThat(failure).isInstanceOfSatisfying(ForcedOrderFailure.class, exception -> {
            assertThat(orders.findById(exception.orderId)).isEmpty();
            assertThat(notifications.orderIds).doesNotContain(exception.orderId);
            assertThat(orderEvents.events).extracting(OrderPlaced::orderId).doesNotContain(exception.orderId);
        });
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(20);
    }

    @Test
    @DisplayName("동시 주문이 함께 재고를 초과하면 하나만 주문과 알림을 확정한다")
    void concurrentOrdersCannotOversell() throws Exception {
        var productId = registerProduct();
        var start = new CountDownLatch(1);
        var countBefore = notifications.orderIds.size();

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> attempt(start, productId));
            var second = executor.submit(() -> attempt(start, productId));
            start.countDown();

            var responses = List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
            assertThat(responses)
                    .extracting(response -> response.getStatus().value())
                    .containsExactlyInAnyOrder(201, 409);
            var conflict = responses.stream()
                    .filter(response -> response.getStatus().value() == 409)
                    .findFirst()
                    .orElseThrow();
            assertThat(RestTestClientResponse.from(conflict))
                    .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                    .bodyJson()
                    .extractingPath("$.code")
                    .satisfies(code -> assertThat(code).isIn("INSUFFICIENT_STOCK", "PRODUCT_CONCURRENT_MODIFICATION"));
        }

        assertThat(readProduct(productId).stockQuantity()).isEqualTo(5);
        assertThat(notifications.orderIds).hasSize(countBefore + 1);
    }

    private EntityExchangeResult<String> attempt(CountDownLatch start, long productId) throws InterruptedException {
        start.await();
        return placeOrder(42L, productId, 15).returnResult(String.class);
    }

    private RestTestClient.ResponseSpec placeOrder(long memberId, long productId, int quantity) {
        return placeOrder("""
                {"memberId":%d,"items":[{"productId":%d,"quantity":%d}]}
                """.formatted(memberId, productId, quantity));
    }

    private RestTestClient.ResponseSpec placeOrder(String request) {
        return client.post()
                .uri("/api/v1/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .exchange();
    }

    private void assertProblem(RestTestClient.ResponseSpec result, HttpStatus status, String code) {
        assertThat(RestTestClientResponse.from(result))
                .hasStatus(status)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo(code);
    }

    private record PlacedOrderResponse(long orderId) {}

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
            var memberId = path.substring(path.lastIndexOf('/') + 1);
            if (memberId.equals("42") || memberId.equals("43") || memberId.equals("44")) {
                var responseId = memberId.equals("44") ? "42" : memberId;
                var body = "{\"id\":%s,\"phoneNumber\":\"01012345678\"}"
                        .formatted(responseId)
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            } else if (path.endsWith("/503")) {
                exchange.sendResponseHeaders(503, -1);
            } else {
                exchange.sendResponseHeaders(404, -1);
            }
        }
    }

    @TestConfiguration
    static class TestAdapters {
        @Bean
        @Primary
        MemberClient memberLookupOutsideTransaction(@Qualifier("memberClient") MemberClient delegate) {
            return memberId -> {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                        .isFalse();

                return delegate.find(memberId);
            };
        }

        @Bean
        RecordingOrderEvents recordingOrderEvents() {
            return new RecordingOrderEvents();
        }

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
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                            .isTrue();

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

    static final class RecordingOrderEvents {
        private final List<OrderPlaced> events = new CopyOnWriteArrayList<>();

        @TransactionalEventListener
        void onOrderPlaced(OrderPlaced event) {
            events.add(event);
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
