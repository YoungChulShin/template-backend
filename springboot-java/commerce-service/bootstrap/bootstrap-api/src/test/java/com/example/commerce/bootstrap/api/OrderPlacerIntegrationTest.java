package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.awaitility.Awaitility.await;

import com.example.commerce.application.domain.order.AdminOrderSearch;
import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderSearch;
import com.example.commerce.application.domain.order.OrderSummary;
import com.example.commerce.application.domain.order.event.OrderPlaced;
import com.example.commerce.application.domain.user.User;
import com.example.commerce.application.port.in.order.OrderPlacementCommand;
import com.example.commerce.application.port.in.order.OrderPlacer;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.application.port.out.notification.OrderNotificationSender;
import com.example.commerce.application.port.out.order.OrderRepository;
import com.example.commerce.application.support.page.Page;
import com.example.commerce.application.support.page.Slice;
import com.example.commerce.bootstrap.api.testsupport.ProductHttpIntegrationTest;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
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
    private static final String VALID_REQUEST = """
            {"items":[{"productId":1,"quantity":1}]}
            """;

    private static final List<String> memberRequestTraceparents = new CopyOnWriteArrayList<>();
    private static final List<String> memberRequestIds = new CopyOnWriteArrayList<>();
    /** 회원 서버가 200 대신 반환할 상태 */
    private static final Map<String, Integer> memberStatuses = new ConcurrentHashMap<>(Map.of("404", 404, "503", 503));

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

        var response =
                placeOrder("42", """
                {"items":[{"productId":%d,"quantity":2},{"productId":%d,"quantity":3}]}
                """.formatted(productId, productId)).returnResult(bodyOf(PlacedOrderResponse.class));

        assertThat(RestTestClientResponse.from(response))
                .hasStatus(HttpStatus.CREATED)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        var body = response.getResponseBody().data();
        assertThat(body).isNotNull();
        var order = orders.findById(body.orderId()).orElseThrow();
        assertThat(order.getId()).isPositive();
        assertThat(order.getItems()).hasSize(2);
        assertThat(order.getTotalAmount().getAmount()).isEqualByComparingTo("62502.50");
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(15);
        await().untilAsserted(() -> assertThat(notifications.orderIds).contains(order.getId()));
        assertThat(orderEvents.events)
                .contains(new OrderPlaced(order.getId(), order.getMemberId(), order.getOrderedAt()));
    }

    @Test
    @DisplayName("요청의 trace ID를 응답, 회원 서비스 호출, 비동기 알림까지 이어 준다")
    void propagatesTraceId() {
        var traceId = "4bf92f3577b34da6a3ce929d0e0e4736";
        var productId = registerProduct();

        var response = client.post()
                .uri("/api/v1/orders")
                .header("traceparent", "00-" + traceId + "-00f067aa0ba902b7-01")
                .header("User-Id", "45")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"items":[{"productId":%d,"quantity":1}]}
                        """.formatted(productId))
                .exchange()
                .returnResult(bodyOf(PlacedOrderResponse.class));

        assertThat(response.getResponseHeaders().getFirst("Trace-Id")).isEqualTo(traceId);
        var orderId = response.getResponseBody().data().orderId();
        await().untilAsserted(() -> assertThat(notifications.traceIds).containsEntry(orderId, traceId));
        // 주문할 때 조회한 회원을 캐시하므로 알림을 보낼 때는 회원 서비스를 호출하지 않는다.
        assertThat(memberRequestTraceparents)
                .filteredOn(traceparent -> traceparent.contains(traceId))
                .hasSize(1);
    }

    @Test
    @DisplayName("주문한 뒤 상품 이름을 바꿔도 주문에는 주문할 때의 이름이 남는다")
    void keepsProductNameAtOrderTime() {
        var productId = registerProduct();
        var orderId = placeOrder("42", "{\"items\":[{\"productId\":%d,\"quantity\":1}]}".formatted(productId))
                .returnResult(bodyOf(PlacedOrderResponse.class))
                .getResponseBody()
                .data()
                .orderId();
        client.patch()
                .uri("/api/v1/admin/products/{productId}", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"컵\",\"price\":1}")
                .exchange();

        var found = client.get()
                .uri("/api/v1/orders/{orderId}", orderId)
                .header("User-Id", "42")
                .exchange();

        assertThat(RestTestClientResponse.from(found))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.data.items[0].productName")
                .isEqualTo("텀블러");
        assertThat(readProduct(productId).name()).isEqualTo("컵");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"quantity\":\"1\"", "\"quantity\":1,\"quantity\":2"})
    @DisplayName("수량을 문자열로 보내거나 두 번 보내면 400으로 거부하고 요청 키를 쓰지 않아, 같은 키로 바로 주문할 수 있다")
    void rejectsMalformedQuantity(String quantity) {
        var productId = registerProduct();
        var key = UUID.randomUUID().toString();

        assertProblem(
                placeOrderWithKey(key, "{\"items\":[{\"productId\":%d,%s}]}".formatted(productId, quantity)),
                HttpStatus.BAD_REQUEST,
                "INVALID_REQUEST");

        var retried = placeOrderWithKey(key, "{\"items\":[{\"productId\":%d,\"quantity\":1}]}".formatted(productId));
        assertThat(RestTestClientResponse.from(retried)).hasStatus(HttpStatus.CREATED);
    }

    private RestTestClient.ResponseSpec placeOrderWithKey(String key, String body) {
        return client.post()
                .uri("/api/v1/orders")
                .header("User-Id", "42")
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange();
    }

    @Test
    @DisplayName("삭제된 상품이 섞인 주문은 상품 없음으로 거부하고 다른 상품의 재고도 바꾸지 않는다")
    void rejectsDeletedProduct() {
        var productId = registerProduct();
        var deletedId = registerProduct();
        client.delete().uri("/api/v1/admin/products/{productId}", deletedId).exchange();

        var result = placeOrder("42", """
                {"items":[{"productId":%d,"quantity":1},{"productId":%d,"quantity":1}]}
                """.formatted(productId, deletedId));

        assertProblem(result, HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND");
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(20);
    }

    @Test
    @DisplayName("같은 회원이 다시 주문하면 회원 서비스를 호출하지 않고 캐시한 회원을 쓴다")
    void cachesFoundMember() {
        var productId = registerProduct();

        assertThat(RestTestClientResponse.from(placeOrder(46L, productId, 1))).hasStatus(HttpStatus.CREATED);
        assertThat(RestTestClientResponse.from(placeOrder(46L, productId, 1))).hasStatus(HttpStatus.CREATED);

        assertThat(memberRequestIds).containsOnlyOnce("46");
    }

    @Test
    @DisplayName("없는 회원이나 조회 실패는 캐시하지 않아, 가입하거나 회원 서비스가 복구되면 바로 주문할 수 있다")
    void doesNotCacheMissingMemberOrFailure() {
        var productId = registerProduct();

        memberStatuses.put("47", 404);
        assertProblem(placeOrder(47L, productId, 1), HttpStatus.NOT_FOUND, "ORDER_MEMBER_NOT_FOUND");
        memberStatuses.put("47", 503);
        assertProblem(placeOrder(47L, productId, 1), HttpStatus.SERVICE_UNAVAILABLE, "ORDER_MEMBER_LOOKUP_UNAVAILABLE");
        memberStatuses.remove("47");

        assertThat(RestTestClientResponse.from(placeOrder(47L, productId, 1))).hasStatus(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("trace ID 없이 요청하면 새로 만들어 오류 응답에도 담는다")
    void returnsNewTraceIdOnError() {
        var response = placeOrder("42", "{}").returnResult(String.class);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getResponseHeaders().getFirst("Trace-Id")).matches("[0-9a-f]{32}");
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
                "{}",
                "{\"items\":[]}",
                "{\"items\":[null]}",
                "{\"items\":[{\"productId\":0,\"quantity\":1}]}",
                "{\"items\":[{\"productId\":1,\"quantity\":0}]}"
            })
    @DisplayName("잘못된 주문 입력은 400을 반환한다")
    void rejectsInvalidOrder(String request) {
        assertProblem(placeOrder("42", request), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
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
                .uri("/api/v1/admin/products/{productId}/stop-sale", productId)
                .exchange();
        assertThat(RestTestClientResponse.from(stopped)).hasStatus(HttpStatus.OK);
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
    @DisplayName("사용자 헤더가 없으면 본문에 회원 ID를 보내도 400을 반환한다")
    void rejectsMissingUserHeaders() {
        var result = client.post()
                .uri("/api/v1/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"memberId":42,"items":[{"productId":1,"quantity":1}]}
                        """)
                .exchange();

        assertProblem(result, HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc"})
    @DisplayName("유효하지 않은 사용자 ID는 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidUserId(String userId) {
        assertProblem(placeOrder(userId, VALID_REQUEST), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("OpenAPI에 주문하기 입력과 주문항목 스키마, 성공·실패 응답을 명시한다")
    void documentsOrderPlacement() {
        var response = client.get().uri("/v3/api-docs").exchange();
        var document =
                assertThat(RestTestClientResponse.from(response)).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/orders'].post";

        document.extractingPath(operation + ".operationId").isEqualTo("placeOrder");
        document.extractingPath("$.components.schemas.PlaceOrderRequest.properties.items.items['$ref']")
                .isEqualTo("#/components/schemas/PlaceOrderRequestItem");
        document.hasPath("$.components.schemas.PlaceOrderRequestItem.properties.quantity");
        document.doesNotHavePath("$.components.schemas.PlaceOrderRequest.properties.memberId");
        document.extractingPath(operation + ".parameters[*].name")
                .asArray()
                .containsExactlyInAnyOrder("User-Id", "Idempotency-Key");
        document.hasPath(operation + ".requestBody.content['application/json'].schema");
        document.hasPath(operation + ".responses['201'].content['application/json'].schema");
        for (var status : List.of("400", "404", "409", "503")) {
            document.hasPath(operation + ".responses['" + status + "'].content['application/json'].schema");
        }
    }

    @Test
    @DisplayName("주문을 저장한 뒤 트랜잭션이 실패하면 주문과 재고를 롤백하고 알림을 보내지 않는다")
    void rollsBackStockAndOrderWithoutNotifying() {
        var productId = registerProduct();

        var failure = catchThrowable(() -> orderPlacer.place(new User(43L), "rollback", command(productId, 3)));

        assertThat(failure).isInstanceOfSatisfying(ForcedOrderFailure.class, exception -> {
            assertThat(orders.findById(exception.orderId)).isEmpty();
            await().during(Duration.ofMillis(300))
                    .atMost(Duration.ofSeconds(5))
                    .untilAsserted(() -> assertThat(notifications.orderIds).doesNotContain(exception.orderId));
            assertThat(orderEvents.events).extracting(OrderPlaced::orderId).doesNotContain(exception.orderId);
        });
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(20);
    }

    @Test
    @DisplayName("먼저 확정한 주문이 재고를 차감하면 다음 주문은 남은 수량을 기준으로 거절한다")
    void rejectsOrderExceedingRemainingStock() {
        var productId = registerProduct();

        assertThat(RestTestClientResponse.from(placeOrder(42L, productId, 15))).hasStatus(HttpStatus.CREATED);
        assertProblem(placeOrder(42L, productId, 15), HttpStatus.CONFLICT, "INSUFFICIENT_STOCK");

        assertThat(readProduct(productId).stockQuantity()).isEqualTo(5);
    }

    private RestTestClient.ResponseSpec placeOrder(long memberId, long productId, int quantity) {
        return placeOrder(String.valueOf(memberId), """
                {"items":[{"productId":%d,"quantity":%d}]}
                """.formatted(productId, quantity));
    }

    private RestTestClient.ResponseSpec placeOrder(String userId, String request) {
        return client.post()
                .uri("/api/v1/orders")
                .header("User-Id", userId)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .exchange();
    }

    private void assertProblem(RestTestClient.ResponseSpec result, HttpStatus status, String code) {
        assertThat(RestTestClientResponse.from(result))
                .hasStatus(status)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo(code);
    }

    private record PlacedOrderResponse(long orderId) {}

    private static OrderPlacementCommand command(long productId, int quantity) {
        return new OrderPlacementCommand(List.of(new OrderPlacementCommand.Item(productId, quantity)));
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
            memberRequestTraceparents.add(
                    Objects.requireNonNullElse(exchange.getRequestHeaders().getFirst("traceparent"), ""));
            var path = exchange.getRequestURI().getPath();
            var memberId = path.substring(path.lastIndexOf('/') + 1);
            memberRequestIds.add(memberId);
            var status = memberStatuses.get(memberId);
            if (status != null) {
                var failure = "{\"success\":false,\"data\":null,\"error\":{\"code\":\"%s\",\"message\":\"\"}}"
                        .formatted(status == 404 ? "MEMBER_NOT_FOUND" : "SERVICE_UNAVAILABLE")
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, failure.length);
                exchange.getResponseBody().write(failure);
                return;
            }

            var responseId = memberId.equals("44") ? "42" : memberId;
            var body = "{\"success\":true,\"data\":{\"id\":%s,\"phoneNumber\":\"01012345678\"},\"error\":null}"
                    .formatted(responseId)
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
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

                @Override
                public void update(Order order) {
                    delegate.update(order);
                }

                @Override
                public Page<OrderSummary> findAll(long memberId, OrderSearch search) {
                    return delegate.findAll(memberId, search);
                }

                @Override
                public Slice<OrderSummary> findAll(AdminOrderSearch search) {
                    return delegate.findAll(search);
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
        private final Map<Long, String> traceIds = new ConcurrentHashMap<>();

        RecordingNotifications(OrderRepository orders, TransactionTemplate readCommittedOrder) {
            this.orders = orders;
            this.readCommittedOrder = readCommittedOrder;
        }

        @Override
        public void sendOrderPlaced(long orderId, String phoneNumber) {
            assertThat(phoneNumber).isEqualTo("01012345678");
            var committedOrder = readCommittedOrder.execute(status -> orders.findById(orderId));
            assertThat(committedOrder).isPresent();
            traceIds.put(orderId, Objects.requireNonNullElse(MDC.get("traceId"), ""));
            orderIds.add(orderId);
        }

        @Override
        public void sendOrderShipped(long orderId, String phoneNumber) {}

        @Override
        public void sendOrderCanceled(long orderId, String phoneNumber) {}
    }

    static final class ForcedOrderFailure extends RuntimeException {
        private final long orderId;

        ForcedOrderFailure(long orderId) {
            super("테스트 주문 저장 실패");
            this.orderId = orderId;
        }
    }
}
