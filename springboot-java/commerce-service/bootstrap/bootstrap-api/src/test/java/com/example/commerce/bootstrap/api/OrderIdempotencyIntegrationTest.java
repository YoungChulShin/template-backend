package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.example.commerce.application.domain.order.event.OrderPlaced;
import com.example.commerce.application.port.out.member.Member;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.bootstrap.api.testsupport.HttpIntegrationTest;
import com.example.commerce.bootstrap.api.testsupport.ProductHttpIntegrationTest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import javax.sql.DataSource;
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
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.containers.GenericContainer;

@Import(OrderIdempotencyIntegrationTest.TestAdapters.class)
@DisplayName("주문 중복 방지 통합 테스트")
class OrderIdempotencyIntegrationTest extends ProductHttpIntegrationTest {
    private static final long UNKNOWN_COMMIT_MEMBER = 45L;
    private static final Result DUPLICATED = new Result(409, null, "ORDER_REQUEST_DUPLICATED");

    @Autowired
    private StringRedisTemplate redis;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    @Qualifier("writerDataSource")
    private DataSource writer;

    @Test
    @DisplayName("같은 키로 다시 주문하면 409를 반환하고 재고를 다시 차감하지 않으며, 키는 1분만 보관한다")
    void rejectsSameKey() {
        var productId = registerProduct();
        assertThat(place(42L, "retry", productId, 5).status()).isEqualTo(201);

        assertThat(place(42L, "retry", productId, 5)).isEqualTo(DUPLICATED);

        assertThat(readProduct(productId).stockQuantity()).isEqualTo(15);
        assertThat(Duration.ofSeconds(redis.getExpire("commerce:order:idempotency:42:retry")))
                .isBetween(Duration.ofSeconds(50), Duration.ofMinutes(1));
    }

    @Test
    @DisplayName("다른 회원은 같은 키를 써도 서로 다른 주문이 된다")
    void separatesKeysByMember() {
        var productId = registerProduct();

        var first = place(42L, "shared", productId, 1);
        var second = place(43L, "shared", productId, 1);

        assertThat(second.status()).isEqualTo(201);
        assertThat(second.orderId()).isNotEqualTo(first.orderId());
    }

    @Test
    @DisplayName("주문에 실패하면 키를 남기지 않아 같은 키로 다시 주문할 수 있다")
    void allowsRetryAfterFailure() {
        var productId = registerProduct();
        assertThat(place(42L, "failed", productId, 21).errorCode()).isEqualTo("INSUFFICIENT_STOCK");

        assertThat(place(42L, "failed", productId, 20).status()).isEqualTo(201);
    }

    @Test
    @DisplayName("주문이 저장됐는지 알 수 없는 오류가 나면 키를 남겨 같은 키로 두 번 주문하지 않는다")
    void keepsKeyWhenCommitResultIsUnknown() {
        var productId = registerProduct();
        assertThat(place(UNKNOWN_COMMIT_MEMBER, "unknown", productId, 1).status())
                .isEqualTo(503);

        assertThat(place(UNKNOWN_COMMIT_MEMBER, "unknown", productId, 1)).isEqualTo(DUPLICATED);

        assertThat(readProduct(productId).stockQuantity()).isEqualTo(19);
    }

    @Test
    @DisplayName("Redis가 늦게 저장해 주문하지 못한 요청의 키는 지워 같은 키로 다시 주문할 수 있다")
    void removesKeyStoredAfterTimeout() {
        var productId = registerProduct();
        var docker = redisContainer().getDockerClient();
        docker.pauseContainerCmd(redisContainer().getContainerId()).exec();
        try {
            assertThat(place(42L, "late", productId, 1).errorCode()).isEqualTo("ORDER_IDEMPOTENCY_UNAVAILABLE");
        } finally {
            docker.unpauseContainerCmd(redisContainer().getContainerId()).exec();
        }

        await().untilAsserted(() ->
                assertThat(redis.hasKey("commerce:order:idempotency:42:late")).isFalse());
        assertThat(place(42L, "late", productId, 1).status()).isEqualTo(201);
    }

    @Test
    @DisplayName("다른 주문과 교착에 빠져 되돌리면 503을 반환하고 재고를 차감하지 않는다")
    void returnsUnavailableOnDeadlock() throws Exception {
        var first = registerProduct();
        var second = registerProduct();
        try (var connection = writer.getConnection();
                var statement = connection.createStatement();
                var client = Executors.newVirtualThreadPerTaskExecutor()) {
            connection.setAutoCommit(false);
            // MySQL은 바꾼 행이 적은 쪽을 되돌리므로 이 트랜잭션이 더 많이 바꾼다.
            for (var i = 0; i < 20; i++) {
                statement.executeUpdate(
                        "INSERT INTO products (name, price, stock_quantity, sale_status, created_at, updated_at) VALUES ('교착', 1, 1, 'ON_SALE', NOW(6), NOW(6))");
            }
            statement.executeUpdate("UPDATE products SET stock_quantity = stock_quantity WHERE id = " + second);
            statement.executeUpdate("UPDATE products SET name = '잠금' WHERE id = " + second);

            var order = client.submit(() -> placeBoth(42L, "deadlock", first, second));
            Thread.sleep(700);
            statement.executeUpdate("UPDATE products SET name = '잠금' WHERE id = " + first);

            assertThat(order.get(10, TimeUnit.SECONDS)).isEqualTo(new Result(503, null, "SERVICE_UNAVAILABLE"));
            connection.rollback();
        }

        assertThat(readProduct(first).stockQuantity()).isEqualTo(20);
        assertThat(placeBoth(42L, "deadlock", first, second).status()).isEqualTo(201);
    }

    @Test
    @DisplayName("같은 키로 동시에 주문해도 주문은 한 건만 만들고 재고도 한 번만 차감한다")
    void placesOnlyOneOrderUnderConcurrentRequests() throws Exception {
        var productId = registerProduct();
        var requests = 8;
        var start = new CountDownLatch(1);

        List<Result> results;
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = IntStream.range(0, requests)
                    .mapToObj(i -> executor.submit(() -> {
                        start.await();
                        return place(44L, "concurrent", productId, 2);
                    }))
                    .toList();
            start.countDown();
            results = new ArrayList<>();
            for (var future : futures) {
                results.add(future.get(20, TimeUnit.SECONDS));
            }
        }

        assertThat(results).filteredOn(result -> result.status() == 201).hasSize(1);
        assertThat(results).filteredOn(DUPLICATED::equals).hasSize(requests - 1);
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(18);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM orders WHERE member_id = 44")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "a.b", "a b", "12345678901234567890123456789012345678901234567890123456789012345"})
    @DisplayName("요청 키의 형식이 잘못되면 400을 반환한다")
    void rejectsInvalidKey(String key) {
        assertThat(place(42L, key, 1L, 1)).isEqualTo(new Result(400, null, "INVALID_REQUEST"));
    }

    @Test
    @DisplayName("주문항목은 100개까지 주문할 수 있고, 넘으면 400을 반환한다")
    void limitsItems() {
        var productId = registerProduct();
        JdbcClient.create(writer)
                .sql("UPDATE products SET stock_quantity = 100 WHERE id = ?")
                .param(productId)
                .update();

        assertThat(placeItems("items-101", productId, 101)).isEqualTo(new Result(400, null, "INVALID_REQUEST"));
        assertThat(placeItems("items-100", productId, 100).status()).isEqualTo(201);
    }

    private Result placeItems(String key, long productId, int count) {
        var item = "{\"productId\":%d,\"quantity\":1}".formatted(productId);

        return place(42L, key, "{\"items\":[%s]}".formatted(String.join(",", Collections.nCopies(count, item))));
    }

    @Test
    @DisplayName("요청 키가 없으면 400을 반환한다")
    void rejectsMissingKey() {
        assertThat(place(42L, null, 1L, 1)).isEqualTo(new Result(400, null, "INVALID_REQUEST"));
    }

    private static GenericContainer<?> redisContainer() {
        return HttpIntegrationTest.redis;
    }

    private Result place(long memberId, String key, long productId, int quantity) {
        return place(memberId, key, """
                {"items":[{"productId":%d,"quantity":%d}]}
                """.formatted(productId, quantity));
    }

    private Result placeBoth(long memberId, String key, long first, long second) {
        return place(memberId, key, """
                {"items":[{"productId":%d,"quantity":1},{"productId":%d,"quantity":1}]}
                """.formatted(first, second));
    }

    private Result place(long memberId, String key, String body) {
        var result = client.post()
                .uri("/api/v1/orders")
                .headers(headers -> {
                    headers.set("User-Id", String.valueOf(memberId));
                    if (key != null) {
                        headers.set("Idempotency-Key", key);
                    }
                })
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange()
                .returnResult(PlaceResponse.class);

        var response = result.getResponseBody();
        return new Result(
                result.getStatus().value(),
                response.data() == null ? null : response.data().orderId(),
                response.error() == null ? null : response.error().code());
    }

    private record Result(int status, Long orderId, String errorCode) {}

    private record PlaceResponse(PlacedOrder data, Error error) {
        record PlacedOrder(long orderId) {}

        record Error(String code) {}
    }

    @TestConfiguration
    static class TestAdapters {
        @Bean
        @Primary
        MemberClient fakeMemberClient() {
            return memberId -> Optional.of(new Member(memberId, "01012345678"));
        }

        @Bean
        UnknownCommit unknownCommit() {
            return new UnknownCommit();
        }
    }

    /** 커밋한 뒤 응답을 받기 전에 DB 연결이 끊긴 상황을 만든다. */
    static final class UnknownCommit {
        @EventListener
        void loseConnectionAfterCommit(OrderPlaced event) {
            if (event.memberId() != UNKNOWN_COMMIT_MEMBER) {
                return;
            }

            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    throw new DataAccessResourceFailureException("커밋 응답을 받지 못했습니다.");
                }
            });
        }
    }
}
