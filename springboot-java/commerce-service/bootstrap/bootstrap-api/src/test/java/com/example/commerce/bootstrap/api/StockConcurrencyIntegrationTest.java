package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.example.commerce.application.port.out.member.Member;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.bootstrap.api.testsupport.ProductHttpIntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;

@Import(StockConcurrencyIntegrationTest.TestAdapters.class)
@DisplayName("재고 동시 변경 통합 테스트")
class StockConcurrencyIntegrationTest extends ProductHttpIntegrationTest {
    private static final Result PLACED = new Result(201, null);
    private static final Result INSUFFICIENT_STOCK = new Result(409, "INSUFFICIENT_STOCK");
    private static final Result OK = new Result(200, null);

    @Autowired
    @Qualifier("writerDataSource")
    private DataSource writer;

    @Test
    @DisplayName("재고보다 많은 주문이 동시에 오면 재고만큼만 성공하고 나머지는 재고 부족으로 거부한다")
    void sellsExactlyAvailableStock() throws Exception {
        var productId = registerProduct();

        var results = runTogether(Collections.nCopies(40, () -> place(productId)));

        assertThat(results).filteredOn(PLACED::equals).hasSize(20);
        assertThat(results).filteredOn(INSUFFICIENT_STOCK::equals).hasSize(20);
        assertThat(readProduct(productId).stockQuantity()).isZero();
    }

    @Test
    @DisplayName("주문하는 동안 상품 정보와 판매 상태를 바꿔도 재고 변경이 사라지지 않는다")
    void keepsStockWhileProductChanges() throws Exception {
        var productId = registerProduct();
        var requests = new ArrayList<Callable<Result>>();
        for (var i = 0; i < 15; i++) {
            requests.add(() -> place(productId));
            requests.add(() -> rename(productId));
            requests.add(() -> post("/api/v1/admin/products/" + productId + "/resume-sale", 42L, null));
        }

        var results = runTogether(requests);

        assertThat(results).filteredOn(PLACED::equals).hasSize(15);
        assertThat(results).filteredOn(OK::equals).hasSize(30);
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(5);
    }

    @Test
    @DisplayName("같은 상품들을 서로 다른 순서로 주문하고 취소해도 교착 없이 모두 처리한다")
    void avoidsDeadlockBetweenOppositeOrders() throws Exception {
        var first = registerProduct();
        var second = registerProduct();
        var orderIds = List.of(placeAndGetId(second, first), placeAndGetId(first, second));
        var requests = new ArrayList<Callable<Result>>();
        for (var i = 0; i < 9; i++) {
            requests.add(() -> place(first, second));
            requests.add(() -> place(second, first));
        }
        orderIds.forEach(orderId -> requests.add(() -> post("/api/v1/orders/" + orderId + "/cancel", 42L, null)));

        var results = runTogether(requests);

        assertThat(results).filteredOn(PLACED::equals).hasSize(18);
        assertThat(results).filteredOn(OK::equals).hasSize(2);
        assertThat(readProduct(first).stockQuantity()).isEqualTo(2);
        assertThat(readProduct(second).stockQuantity()).isEqualTo(2);
    }

    @Test
    @DisplayName("상품이 잠겨 있으면 그 상품의 주문만 기다렸다가 새로 확정된 재고로 처리하고, 조회와 다른 상품의 주문은 기다리지 않는다")
    void blocksOnlyChangesOfLockedProduct() throws Exception {
        var locked = registerProduct();
        var other = registerProduct();
        try (var connection = writer.getConnection();
                var statement = connection.createStatement();
                var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            connection.setAutoCommit(false);
            statement
                    .executeQuery("SELECT id FROM products WHERE id = " + locked + " FOR UPDATE")
                    .close();

            var waiting = executor.submit(() -> place(locked));
            var startedAt = Instant.now();
            assertThat(readProduct(locked).stockQuantity()).isEqualTo(20);
            assertThat(this.client
                            .get()
                            .uri("/api/v1/products?size=100")
                            .exchange()
                            .returnResult()
                            .getStatus()
                            .value())
                    .isEqualTo(200);
            assertThat(place(other)).isEqualTo(PLACED);
            assertThat(Duration.between(startedAt, Instant.now())).isLessThan(Duration.ofSeconds(2));
            await().during(Duration.ofMillis(300)).until(() -> !waiting.isDone());

            statement.executeUpdate("UPDATE products SET stock_quantity = 3 WHERE id = " + locked);
            connection.commit();
            assertThat(waiting.get(5, TimeUnit.SECONDS)).isEqualTo(PLACED);
            assertThat(readProduct(locked).stockQuantity()).isEqualTo(2);
        }
    }

    private static List<Result> runTogether(List<Callable<Result>> requests) throws Exception {
        var start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = requests.stream()
                    .map(request -> executor.submit(() -> {
                        start.await();
                        return request.call();
                    }))
                    .toList();
            start.countDown();

            var results = new ArrayList<Result>();
            for (var future : futures) {
                results.add(future.get(20, TimeUnit.SECONDS));
            }
            return results;
        }
    }

    private Result place(long... productIds) {
        return post("/api/v1/orders", 42L, orderOf(productIds));
    }

    private long placeAndGetId(long... productIds) {
        return exchange("/api/v1/orders", 42L, orderOf(productIds))
                .body()
                .data()
                .orderId();
    }

    private static String orderOf(long... productIds) {
        var items = IntStream.range(0, productIds.length)
                .mapToObj(i -> "{\"productId\":%d,\"quantity\":1}".formatted(productIds[i]))
                .toList();

        return "{\"items\":[%s]}".formatted(String.join(",", items));
    }

    private Result rename(long productId) {
        var status = client.patch()
                .uri("/api/v1/admin/products/{productId}", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"보온 텀블러\",\"price\":1000}")
                .exchange()
                .returnResult()
                .getStatus();

        return new Result(status.value(), null);
    }

    private Result post(String uri, long memberId, String body) {
        var response = exchange(uri, memberId, body);
        var error = response.body().error();

        return new Result(response.status(), error == null ? null : error.code());
    }

    private Exchange exchange(String uri, long memberId, String body) {
        var request = client.post()
                .uri(uri)
                .header("User-Id", String.valueOf(memberId))
                .header("Idempotency-Key", UUID.randomUUID().toString());
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).body(body);
        }
        var result = request.exchange().returnResult(Response.class);

        return new Exchange(result.getStatus().value(), result.getResponseBody());
    }

    private record Result(int status, String errorCode) {}

    private record Exchange(int status, Response body) {}

    private record Response(Data data, Error error) {
        record Data(long orderId) {}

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
