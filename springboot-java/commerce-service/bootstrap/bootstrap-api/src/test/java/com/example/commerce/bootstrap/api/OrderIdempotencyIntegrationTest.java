package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.application.port.out.member.Member;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.bootstrap.api.testsupport.ProductHttpIntegrationTest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;

@Import(OrderIdempotencyIntegrationTest.TestAdapters.class)
@DisplayName("주문 중복 방지 통합 테스트")
class OrderIdempotencyIntegrationTest extends ProductHttpIntegrationTest {
    private static final Result DUPLICATED = new Result(409, null, "ORDER_REQUEST_DUPLICATED");

    @Autowired
    private StringRedisTemplate redis;

    @Autowired
    private JdbcClient jdbc;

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
    @DisplayName("요청 키가 없으면 400을 반환한다")
    void rejectsMissingKey() {
        assertThat(place(42L, null, 1L, 1)).isEqualTo(new Result(400, null, "INVALID_REQUEST"));
    }

    private Result place(long memberId, String key, long productId, int quantity) {
        var result = client.post()
                .uri("/api/v1/orders")
                .headers(headers -> {
                    headers.set("User-Id", String.valueOf(memberId));
                    if (key != null) {
                        headers.set("Idempotency-Key", key);
                    }
                })
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"items":[{"productId":%d,"quantity":%d}]}
                        """.formatted(productId, quantity))
                .exchange()
                .returnResult(PlaceResponse.class);

        var body = result.getResponseBody();
        return new Result(
                result.getStatus().value(),
                body.data() == null ? null : body.data().orderId(),
                body.error() == null ? null : body.error().code());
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
    }
}
