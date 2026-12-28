package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.port.out.member.Member;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.application.port.out.notification.OrderNotificationSender;
import com.example.commerce.application.port.out.product.ProductRepository;
import com.example.commerce.application.support.page.Slice;
import com.example.commerce.bootstrap.api.testsupport.OrderHttpIntegrationTest;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Import(OrderCancelIntegrationTest.TestAdapters.class)
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("주문 취소 HTTP 통합 테스트")
class OrderCancelIntegrationTest extends OrderHttpIntegrationTest {
    @Autowired
    private RecordingNotifications notifications;

    @Autowired
    private FailingProductRepository products;

    @Test
    @DisplayName("주문자가 주문을 취소하면 200을 반환하고 취소 상태로 바뀌며 재고가 복원되고 취소 문자를 보낸다")
    void cancelsOrderAndRestoresStock() {
        var productId = registerProduct();
        var orderId = placeOrder(productId);
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(15);

        assertThat(RestTestClientResponse.from(cancel(orderId, "42"))).hasStatus(HttpStatus.OK);

        assertThat(status(orderId)).isEqualTo("CANCELED");
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(20);
        await().untilAsserted(() -> assertThat(notifications.canceled).contains(new Canceled(orderId, "01012345678")));
    }

    @Test
    @DisplayName("요청과 응답을 같은 trace ID의 JSON 로그로 남긴다")
    void logsRequestAndResponseAsJson(CapturedOutput output) {
        var result = cancel(Long.MAX_VALUE, "42").returnResult(String.class);

        var uri = "/api/v1/orders/" + Long.MAX_VALUE + "/cancel";
        await().untilAsserted(() -> assertThat(logs(output, uri, true))
                .singleElement()
                .satisfies(log -> {
                    assertThat(log.path("message").asString()).isEqualTo("응답 POST " + uri + " 404");
                    assertThat(log.path("service").asString()).isEqualTo("commerce-service");
                    assertThat(log.path("trace_id").asString())
                            .isEqualTo(result.getResponseHeaders().getFirst("Trace-Id"));
                    assertThat(log.path("level").asString()).isEqualTo("INFO");
                    assertThat(log.path("http_method").asString()).isEqualTo("POST");
                    assertThat(log.path("http_status").asInt()).isEqualTo(404);
                    assertThat(log.path("url_pattern").asString()).isEqualTo("/api/v1/orders/{orderId}/cancel");
                    assertThat(log.path("elapsed_ms").isNumber()).isTrue();
                    assertThat(log.path("user_id").asString()).isEqualTo("42");
                    assertThat(log.path("response_body").asString()).contains("ORDER_NOT_FOUND");
                }));
        assertThat(logs(output, uri, false)).singleElement().satisfies(log -> {
            assertThat(log.path("message").asString()).isEqualTo("요청 POST " + uri);
            assertThat(log.path("url_pattern").asString()).isEqualTo("/api/v1/orders/{orderId}/cancel");
        });
    }

    @Test
    @DisplayName("없는 주소나 지원하지 않는 메서드로 요청해도 요청과 응답을 로그에 남긴다")
    void logsUnmappedRequests(CapturedOutput output) {
        assertProblem(client.get().uri("/api/v1/unknown").exchange(), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        assertProblem(
                client.delete().uri("/api/v1/orders").exchange(), HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED");

        for (var uri : List.of("/api/v1/unknown", "/api/v1/orders")) {
            await().untilAsserted(() -> assertThat(logs(output, uri, true)).hasSize(1));
            assertThat(logs(output, uri, false))
                    .singleElement()
                    .satisfies(log -> assertThat(log.has("url_pattern")).isFalse());
        }
    }

    @Test
    @DisplayName("다른 회원의 주문을 취소하면 404를 반환하고 주문과 재고를 바꾸지 않는다")
    void hidesOtherMembersOrder() {
        var productId = registerProduct();
        var orderId = placeOrder(productId);

        assertProblem(cancel(orderId, "43"), HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND");

        assertThat(status(orderId)).isEqualTo("ORDERED");
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(15);
    }

    @Test
    @DisplayName("발송한 주문을 취소하면 409를 반환하고 재고를 복원하지 않는다")
    void rejectsCancelingShippedOrder() {
        var productId = registerProduct();
        var orderId = placeOrder(productId);
        var shipped = client.post()
                .uri("/api/v1/admin/orders/{orderId}/ship", orderId)
                .exchange();
        assertThat(RestTestClientResponse.from(shipped)).hasStatus(HttpStatus.OK);

        assertProblem(cancel(orderId, "42"), HttpStatus.CONFLICT, "ORDER_STATUS_NOT_ALLOWED");

        assertThat(status(orderId)).isEqualTo("SHIPPING");
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(15);
    }

    @Test
    @DisplayName("같은 주문을 동시에 취소하면 한 요청만 성공하고 재고는 한 번만 복원되며 취소 문자도 한 번만 보낸다")
    void cancelsOnlyOnceUnderConcurrentRequests() throws Exception {
        var productId = registerProduct();
        var orderId = placeOrder(productId);
        var requests = 8;
        var ready = new CountDownLatch(requests);
        var start = new CountDownLatch(1);

        List<Integer> statuses;
        try (var executor = Executors.newFixedThreadPool(requests)) {
            var futures = IntStream.range(0, requests)
                    .mapToObj(i -> executor.submit(() -> {
                        ready.countDown();
                        start.await();
                        return cancel(orderId, "42")
                                .returnResult(String.class)
                                .getStatus()
                                .value();
                    }))
                    .toList();
            ready.await();
            start.countDown();
            statuses = futures.stream()
                    .map(future -> {
                        try {
                            return future.get();
                        } catch (Exception exception) {
                            throw new IllegalStateException(exception);
                        }
                    })
                    .toList();
        }

        assertThat(statuses).filteredOn(status -> status == 200).hasSize(1);
        assertThat(statuses).filteredOn(status -> status == 409).hasSize(requests - 1);
        assertThat(status(orderId)).isEqualTo("CANCELED");
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(20);
        await().during(Duration.ofMillis(300))
                .atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> assertThat(notifications.canceled)
                        .filteredOn(canceled -> canceled.orderId() == orderId)
                        .hasSize(1));
    }

    @Test
    @DisplayName("재고 복원을 저장하지 못하면 주문 취소도 롤백하고 취소 문자를 보내지 않는다")
    void rollsBackCancelWhenStockCannotBeRestored(CapturedOutput output) {
        var productId = registerProduct();
        var orderId = placeOrder(productId);
        products.failOn(productId);

        var result = cancel(orderId, "42").returnResult(String.class);

        assertThat(result.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result.getResponseBody()).contains("INTERNAL_ERROR").doesNotContain("테스트 재고 저장 실패");
        var traceId = result.getResponseHeaders().getFirst("Trace-Id");
        assertThat(output.getOut().lines())
                .filteredOn(line -> line.contains("예상하지 못한 오류가 발생했습니다."))
                .singleElement()
                .asString()
                .contains("\"trace_id\":\"" + traceId + "\"", "테스트 재고 저장 실패");
        await().untilAsserted(() -> assertThat(logs(output, "/api/v1/orders/" + orderId + "/cancel", true))
                .singleElement()
                .satisfies(log -> {
                    assertThat(log.path("level").asString()).isEqualTo("ERROR");
                    assertThat(log.path("http_status").asInt()).isEqualTo(500);
                }));
        products.failOn(null);
        assertThat(status(orderId)).isEqualTo("ORDERED");
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(15);
        await().during(Duration.ofMillis(300))
                .atMost(Duration.ofSeconds(5))
                .untilAsserted(
                        () -> assertThat(notifications.canceled).noneMatch(canceled -> canceled.orderId() == orderId));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc"})
    @DisplayName("유효하지 않은 주문 ID 또는 사용자 ID는 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidIds(String id) {
        assertProblem(cancel(id, "42"), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
        assertProblem(cancel(1L, id), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("사용자 헤더가 없으면 400과 입력 오류 코드를 반환한다")
    void rejectsMissingUserHeaders() {
        var result = client.post().uri("/api/v1/orders/{orderId}/cancel", 1L).exchange();

        assertProblem(result, HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("OpenAPI에 주문 취소의 사용자 헤더와 성공·오류 응답을 문서화한다")
    void documentsOrderCancel() {
        var response = client.get().uri("/v3/api-docs").exchange();
        var document =
                assertThat(RestTestClientResponse.from(response)).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/orders/{orderId}/cancel'].post";

        document.extractingPath(operation + ".operationId").isEqualTo("cancelOrder");
        document.extractingPath(operation + ".parameters[?(@.in == 'header')].name")
                .asArray()
                .containsExactly("User-Id");
        document.hasPath(operation + ".responses['200']");
        for (var status : List.of("400", "404", "409")) {
            document.hasPath(operation + ".responses['" + status + "'].content['application/json'].schema");
        }
    }

    /** 주문 API로 상품 5개를 주문한다. 재고 20개 중 15개가 남는다. */
    private long placeOrder(long productId) {
        var result = client.post()
                .uri("/api/v1/orders")
                .header("User-Id", "42")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"items":[{"productId":%d,"quantity":2},{"productId":%d,"quantity":3}]}
                        """.formatted(productId, productId))
                .exchange()
                .returnResult(bodyOf(PlacedOrder.class));

        assertThat(RestTestClientResponse.from(result)).hasStatus(HttpStatus.CREATED);
        return result.getResponseBody().data().orderId();
    }

    private RestTestClient.ResponseSpec cancel(Object orderId, String memberId) {
        return client.post()
                .uri("/api/v1/orders/{orderId}/cancel", orderId)
                .header("User-Id", memberId)
                .exchange();
    }

    private String status(long orderId) {
        var response = client.get()
                .uri("/api/v1/orders/{orderId}", orderId)
                .header("User-Id", "42")
                .exchange()
                .returnResult(bodyOf(OrderStatusOnly.class));

        assertThat(RestTestClientResponse.from(response)).hasStatusOk();
        return response.getResponseBody().data().status();
    }

    /** JSON으로 출력된 로그 중 해당 요청의 요청 로그 또는 응답 로그를 찾는다. */
    private static List<JsonNode> logs(CapturedOutput output, String uri, boolean response) {
        return output.getOut()
                .lines()
                .filter(line -> line.startsWith("{"))
                .map(JsonMapper.shared()::readTree)
                .filter(log -> log.path("url_path").asString("").equals(uri) && log.has("http_status") == response)
                .toList();
    }

    private void assertProblem(RestTestClient.ResponseSpec result, HttpStatus status, String code) {
        assertThat(RestTestClientResponse.from(result))
                .hasStatus(status)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo(code);
    }

    private record PlacedOrder(long orderId) {}

    private record OrderStatusOnly(String status) {}

    private record Canceled(long orderId, String phoneNumber) {}

    @TestConfiguration
    static class TestAdapters {
        @Bean
        @Primary
        MemberClient fakeMemberClient() {
            return memberId -> Optional.of(new Member(memberId, "01012345678"));
        }

        @Bean
        @Primary
        RecordingNotifications recordingNotifications() {
            return new RecordingNotifications();
        }

        @Bean
        @Primary
        FailingProductRepository failingProductRepository(@Qualifier("productRepository") ProductRepository delegate) {
            return new FailingProductRepository(delegate);
        }
    }

    static final class RecordingNotifications implements OrderNotificationSender {
        private final List<Canceled> canceled = new CopyOnWriteArrayList<>();

        @Override
        public void sendOrderPlaced(long orderId, String phoneNumber) {}

        @Override
        public void sendOrderShipped(long orderId, String phoneNumber) {}

        @Override
        public void sendOrderCanceled(long orderId, String phoneNumber) {
            canceled.add(new Canceled(orderId, phoneNumber));
        }
    }

    /** 지정한 상품의 변경 저장을 실패시켜, 재고 복원 실패 시 주문 취소가 함께 롤백되는지 확인한다. */
    static final class FailingProductRepository implements ProductRepository {
        private final ProductRepository delegate;
        private volatile Long failingProductId;

        FailingProductRepository(ProductRepository delegate) {
            this.delegate = delegate;
        }

        void failOn(Long productId) {
            failingProductId = productId;
        }

        @Override
        public Optional<Product> findById(long id) {
            return delegate.findById(id);
        }

        @Override
        public Optional<Product> findByIdForUpdate(long id) {
            return delegate.findByIdForUpdate(id);
        }

        @Override
        public Optional<Product> findByIdForUpdateIncludingDeleted(long id) {
            return delegate.findByIdForUpdateIncludingDeleted(id);
        }

        @Override
        public Slice<Product> findAll(ProductSearch search) {
            return delegate.findAll(search);
        }

        @Override
        public Product save(Product product) {
            return delegate.save(product);
        }

        @Override
        public Product update(Product product) {
            if (product.getId().equals(failingProductId)) {
                throw new IllegalStateException("테스트 재고 저장 실패");
            }
            return delegate.update(product);
        }
    }
}
