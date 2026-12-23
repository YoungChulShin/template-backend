package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.example.commerce.application.port.out.member.Member;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.application.port.out.notification.OrderNotificationSender;
import com.example.commerce.bootstrap.api.testsupport.OrderHttpIntegrationTest;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@Import(OrderShipIntegrationTest.TestAdapters.class)
@DisplayName("주문 발송 처리 HTTP 통합 테스트")
class OrderShipIntegrationTest extends OrderHttpIntegrationTest {
    private static final long UNREACHABLE_MEMBER_ID = 503L;
    private static final long SLOW_MEMBER_ID = 44L;
    private static final CountDownLatch slowMemberLookup = new CountDownLatch(1);

    @Autowired
    private RecordingNotifications notifications;

    @Test
    @DisplayName("주문 완료 주문을 발송하면 204를 반환하고 배송 중으로 바뀌며 주문자에게 발송 알림을 보낸다")
    void shipsOrderAndNotifies() {
        var orderId = saveOrder(42L, registerProduct());

        assertThat(RestTestClientResponse.from(ship(orderId))).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(status(orderId, 42L)).isEqualTo("SHIPPING");
        await().untilAsserted(() -> assertThat(notifications.shipped).contains(new Shipped(orderId, "01012345678")));
        assertThat(notifications.threadName).startsWith("notification-");
    }

    @Test
    @DisplayName("이미 발송한 주문을 다시 발송하면 409를 반환하고 알림을 다시 보내지 않는다")
    void rejectsShippingTwice() {
        var orderId = saveOrder(42L, registerProduct());
        assertThat(RestTestClientResponse.from(ship(orderId))).hasStatus(HttpStatus.NO_CONTENT);

        assertProblem(ship(orderId), HttpStatus.CONFLICT, "ORDER_STATUS_NOT_ALLOWED");
        await().during(Duration.ofMillis(300))
                .atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> assertThat(notifications.shipped)
                        .filteredOn(shipped -> shipped.orderId() == orderId)
                        .hasSize(1));
    }

    @Test
    @DisplayName("같은 주문을 동시에 발송하면 한 요청만 성공하고 나머지는 409를 반환하며 알림은 한 번만 보낸다")
    void shipsOnlyOnceUnderConcurrentRequests() throws Exception {
        var orderId = saveOrder(42L, registerProduct());
        var requests = 8;
        var ready = new CountDownLatch(requests);
        var start = new CountDownLatch(1);

        List<Integer> statuses;
        try (var executor = Executors.newFixedThreadPool(requests)) {
            var futures = IntStream.range(0, requests)
                    .mapToObj(i -> executor.submit(() -> {
                        ready.countDown();
                        start.await();
                        return ship(orderId)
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

        assertThat(statuses).filteredOn(status -> status == 204).hasSize(1);
        assertThat(statuses).filteredOn(status -> status == 409).hasSize(requests - 1);
        assertThat(status(orderId, 42L)).isEqualTo("SHIPPING");
        await().during(Duration.ofMillis(300))
                .atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> assertThat(notifications.shipped)
                        .filteredOn(shipped -> shipped.orderId() == orderId)
                        .hasSize(1));
    }

    @Test
    @DisplayName("주문자 조회에 실패해 알림을 보내지 못해도 발송 처리는 성공한다")
    void shipsEvenIfNotificationFails() {
        var orderId = saveOrder(UNREACHABLE_MEMBER_ID, registerProduct());

        assertThat(RestTestClientResponse.from(ship(orderId))).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(status(orderId, UNREACHABLE_MEMBER_ID)).isEqualTo("SHIPPING");
        await().during(Duration.ofMillis(300))
                .atMost(Duration.ofSeconds(5))
                .untilAsserted(
                        () -> assertThat(notifications.shipped).noneMatch(shipped -> shipped.orderId() == orderId));
    }

    @Test
    @DisplayName("주문자 조회가 지연돼도 발송 처리는 알림을 기다리지 않고 응답한다")
    void respondsWithoutWaitingForNotification() {
        var orderId = saveOrder(SLOW_MEMBER_ID, registerProduct());

        assertThat(RestTestClientResponse.from(ship(orderId))).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(notifications.shipped).noneMatch(shipped -> shipped.orderId() == orderId);
        slowMemberLookup.countDown();
        await().untilAsserted(() -> assertThat(notifications.shipped).contains(new Shipped(orderId, "01012345678")));
    }

    @Test
    @DisplayName("존재하지 않는 주문은 404와 주문 없음 코드를 반환한다")
    void returnsNotFoundForMissingOrder() {
        assertProblem(ship(Long.MAX_VALUE), HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc"})
    @DisplayName("유효하지 않은 주문 ID는 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidOrderId(String orderId) {
        assertProblem(ship(orderId), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("OpenAPI에 주문 발송 처리의 성공과 오류 응답을 문서화한다")
    void documentsOrderShipping() {
        var response = client.get().uri("/v3/api-docs").exchange();
        var document =
                assertThat(RestTestClientResponse.from(response)).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/orders/{orderId}/ship'].post";

        document.extractingPath(operation + ".operationId").isEqualTo("shipOrder");
        document.hasPath(operation + ".responses['204']");
        for (var status : List.of("400", "404", "409")) {
            document.hasPath(operation + ".responses['" + status + "'].content['application/problem+json'].schema");
        }
    }

    private RestTestClient.ResponseSpec ship(Object orderId) {
        return client.post().uri("/api/v1/orders/{orderId}/ship", orderId).exchange();
    }

    private String status(long orderId, long memberId) {
        var result = client.get()
                .uri("/api/v1/orders/{orderId}", orderId)
                .header("X-User-Id", String.valueOf(memberId))
                .exchange();

        var response = result.returnResult(OrderStatusOnly.class);
        assertThat(RestTestClientResponse.from(response)).hasStatusOk();
        return response.getResponseBody().status();
    }

    private void assertProblem(RestTestClient.ResponseSpec result, HttpStatus status, String code) {
        assertThat(RestTestClientResponse.from(result))
                .hasStatus(status)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo(code);
    }

    private record OrderStatusOnly(String status) {}

    private record Shipped(long orderId, String phoneNumber) {}

    @TestConfiguration
    static class TestAdapters {
        @Bean
        @Primary
        MemberClient fakeMemberClient() {
            return memberId -> {
                if (memberId == UNREACHABLE_MEMBER_ID) {
                    throw new IllegalStateException("테스트 회원 서비스 장애");
                }
                if (memberId == SLOW_MEMBER_ID) {
                    awaitSlowMemberLookup();
                }
                return Optional.of(new Member(memberId, "01012345678"));
            };
        }

        private static void awaitSlowMemberLookup() {
            try {
                slowMemberLookup.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                throw new IllegalStateException(exception);
            }
        }

        @Bean
        @Primary
        RecordingNotifications recordingNotifications() {
            return new RecordingNotifications();
        }
    }

    static final class RecordingNotifications implements OrderNotificationSender {
        private final List<Shipped> shipped = new CopyOnWriteArrayList<>();
        private volatile String threadName;

        @Override
        public void sendOrderPlaced(long orderId, String phoneNumber) {}

        @Override
        public void sendOrderShipped(long orderId, String phoneNumber) {
            threadName = Thread.currentThread().getName();
            shipped.add(new Shipped(orderId, phoneNumber));
        }

        @Override
        public void sendOrderCanceled(long orderId, String phoneNumber) {}
    }
}
