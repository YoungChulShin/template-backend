package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.PlaceOrderCommand;
import com.example.commerce.application.domain.shared.Money;
import com.example.commerce.application.port.out.order.OrderRepository;
import com.example.commerce.bootstrap.api.testsupport.ProductHttpIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@DisplayName("주문 상세 조회 HTTP 통합 테스트")
class OrderLookupIntegrationTest extends ProductHttpIntegrationTest {
    private static final Instant ORDERED_AT = Instant.parse("2026-12-20T01:23:45.123456Z");

    @Autowired
    private OrderRepository orders;

    @Test
    @DisplayName("주문자는 주문 상태, 총액, 주문일시와 주문항목을 조회할 수 있다")
    void findsOwnOrder() {
        var productId = registerProduct();
        var orderId = saveOrder(42L, productId);

        var result = findOrder(orderId, "42");

        assertThat(RestTestClientResponse.from(result))
                .hasStatusOk()
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {
                          "orderId": %d,
                          "memberId": 42,
                          "status": "ORDERED",
                          "totalAmount": 37501.50,
                          "orderedAt": "2026-12-20T01:23:45.123456Z",
                          "items": [
                            {"productId": %d, "orderPrice": 12500.50, "quantity": 2, "itemAmount": 25001.00},
                            {"productId": %d, "orderPrice": 12500.50, "quantity": 1, "itemAmount": 12500.50}
                          ]
                        }
                        """.formatted(orderId, productId, productId));
    }

    @Test
    @DisplayName("존재하지 않는 주문은 404와 주문 없음 코드를 반환한다")
    void returnsNotFoundForMissingOrder() {
        assertProblem(findOrder(Long.MAX_VALUE, "42"), HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND");
    }

    @Test
    @DisplayName("다른 회원의 주문은 존재를 드러내지 않도록 404와 주문 없음 코드를 반환한다")
    void hidesOtherMembersOrder() {
        var orderId = saveOrder(42L, registerProduct());

        assertProblem(findOrder(orderId, "43"), HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc"})
    @DisplayName("유효하지 않은 주문 ID는 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidOrderId(String orderId) {
        assertProblem(findOrder(orderId, "42"), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc"})
    @DisplayName("유효하지 않은 요청 회원 ID는 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidMemberId(String memberId) {
        assertProblem(findOrder(1L, memberId), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("요청 회원 ID 헤더가 없으면 400과 입력 오류 코드를 반환한다")
    void rejectsMissingMemberId() {
        var result = client.get().uri("/api/v1/orders/{orderId}", 1L).exchange();

        assertProblem(result, HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("OpenAPI에 주문 상세 조회의 요청 회원 헤더와 성공·오류 응답을 문서화한다")
    void documentsOrderLookup() {
        var response = client.get().uri("/v3/api-docs").exchange();
        var document =
                assertThat(RestTestClientResponse.from(response)).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/orders/{orderId}'].get";

        document.extractingPath(operation + ".operationId").isEqualTo("findOrder");
        document.extractingPath("$.components.schemas.FindOrderResponse.properties.items.items['$ref']")
                .isEqualTo("#/components/schemas/FindOrderResponseItem");
        document.hasPath("$.components.schemas.FindOrderResponseItem.properties.itemAmount");
        document.extractingPath(operation + ".parameters[?(@.in == 'header')].name")
                .asArray()
                .containsExactly("X-Member-Id");
        document.hasPath(operation + ".responses['200'].content['application/json'].schema");
        for (var status : List.of("400", "404")) {
            document.hasPath(operation + ".responses['" + status + "'].content['application/problem+json'].schema");
        }
    }

    private long saveOrder(long memberId, long productId) {
        var price = Money.of(new BigDecimal("12500.50"));
        var command = new PlaceOrderCommand(
                memberId,
                List.of(
                        new PlaceOrderCommand.Item(productId, price, 2),
                        new PlaceOrderCommand.Item(productId, price, 1)));

        return orders.save(Order.place(command, ORDERED_AT)).getId();
    }

    private RestTestClient.ResponseSpec findOrder(Object orderId, String memberId) {
        return client.get()
                .uri("/api/v1/orders/{orderId}", orderId)
                .header("X-Member-Id", memberId)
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
}
