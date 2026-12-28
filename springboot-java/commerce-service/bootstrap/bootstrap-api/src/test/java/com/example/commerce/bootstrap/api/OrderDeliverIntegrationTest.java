package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.bootstrap.api.testsupport.OrderHttpIntegrationTest;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@DisplayName("주문 배송 완료 처리 HTTP 통합 테스트")
class OrderDeliverIntegrationTest extends OrderHttpIntegrationTest {
    @Test
    @DisplayName("발송한 주문을 배송 완료하면 200을 반환하고 배송 완료 상태로 바뀐다")
    void deliversShippedOrder() {
        var orderId = saveOrder(42L, registerProduct());
        assertThat(RestTestClientResponse.from(post(orderId, "ship"))).hasStatus(HttpStatus.OK);

        assertThat(RestTestClientResponse.from(post(orderId, "deliver"))).hasStatus(HttpStatus.OK);

        assertThat(status(orderId)).isEqualTo("DELIVERED");
    }

    @Test
    @DisplayName("발송 전 주문을 배송 완료하면 409를 반환하고 상태를 바꾸지 않는다")
    void rejectsDeliveringOrderedOrder() {
        var orderId = saveOrder(42L, registerProduct());

        assertProblem(post(orderId, "deliver"), HttpStatus.CONFLICT, "ORDER_STATUS_NOT_ALLOWED");
        assertThat(status(orderId)).isEqualTo("ORDERED");
    }

    @Test
    @DisplayName("이미 배송 완료한 주문을 다시 배송 완료하면 409를 반환한다")
    void rejectsDeliveringTwice() {
        var orderId = saveOrder(42L, registerProduct());
        assertThat(RestTestClientResponse.from(post(orderId, "ship"))).hasStatus(HttpStatus.OK);
        assertThat(RestTestClientResponse.from(post(orderId, "deliver"))).hasStatus(HttpStatus.OK);

        assertProblem(post(orderId, "deliver"), HttpStatus.CONFLICT, "ORDER_STATUS_NOT_ALLOWED");
    }

    @Test
    @DisplayName("존재하지 않는 주문은 404와 주문 없음 코드를 반환한다")
    void returnsNotFoundForMissingOrder() {
        assertProblem(post(Long.MAX_VALUE, "deliver"), HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc"})
    @DisplayName("유효하지 않은 주문 ID는 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidOrderId(String orderId) {
        assertProblem(post(orderId, "deliver"), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("OpenAPI에 주문 배송 완료 처리의 성공과 오류 응답을 문서화한다")
    void documentsOrderDelivery() {
        var response = client.get().uri("/v3/api-docs").exchange();
        var document =
                assertThat(RestTestClientResponse.from(response)).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/admin/orders/{orderId}/deliver'].post";

        document.extractingPath(operation + ".operationId").isEqualTo("deliverOrder");
        document.hasPath(operation + ".responses['200']");
        for (var status : List.of("400", "404", "409")) {
            document.hasPath(operation + ".responses['" + status + "'].content['application/json'].schema");
        }
    }

    private RestTestClient.ResponseSpec post(Object orderId, String action) {
        return client.post()
                .uri("/api/v1/admin/orders/{orderId}/" + action, orderId)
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

    private void assertProblem(RestTestClient.ResponseSpec result, HttpStatus status, String code) {
        assertThat(RestTestClientResponse.from(result))
                .hasStatus(status)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo(code);
    }

    private record OrderStatusOnly(String status) {}
}
