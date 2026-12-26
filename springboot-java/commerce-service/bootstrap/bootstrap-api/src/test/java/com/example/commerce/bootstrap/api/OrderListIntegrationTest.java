package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.bootstrap.api.testsupport.OrderHttpIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@DisplayName("내 주문 목록 조회 HTTP 통합 테스트")
class OrderListIntegrationTest extends OrderHttpIntegrationTest {
    @Autowired
    @Qualifier("writerDataSource")
    private DataSource writer;

    @Test
    @DisplayName("요청 회원의 주문만 최신순으로 나누어 조회하고 주문 상태로 필터링할 수 있다")
    void listsOwnOrdersNewestFirstWithStatusFilter() {
        var productId = registerProduct();
        var first = saveOrder(42L, productId);
        var second = saveOrder(42L, productId);
        var third = saveOrder(42L, productId);
        saveOrder(43L, productId);
        // 상태 변경 API가 아직 없어 취소 상태는 DB로 만든다.
        JdbcClient.create(writer)
                .sql("UPDATE orders SET status = 'CANCELED' WHERE id = ?")
                .param(second)
                .update();

        var all = list("42", "");
        assertThat(all.content()).extracting(OrderSummary::orderId).containsExactly(third, second, first);
        assertThat(all.content().getFirst())
                .isEqualTo(new OrderSummary(third, "ORDERED", new BigDecimal("37501.50"), ORDERED_AT));
        assertThat(all.currentPage()).isZero();
        assertThat(all.size()).isEqualTo(20);
        assertThat(all.totalElements()).isEqualTo(3);
        assertThat(all.totalPages()).isEqualTo(1);
        assertThat(all.hasNext()).isFalse();
        assertThat(all.hasPrevious()).isFalse();

        var ordered = list("42", "?status=ORDERED&page=1&size=1");
        assertThat(ordered.content()).extracting(OrderSummary::orderId).containsExactly(first);
        assertThat(ordered.currentPage()).isEqualTo(1);
        assertThat(ordered.size()).isEqualTo(1);
        assertThat(ordered.totalElements()).isEqualTo(2);
        assertThat(ordered.totalPages()).isEqualTo(2);
        assertThat(ordered.hasNext()).isFalse();
        assertThat(ordered.hasPrevious()).isTrue();

        var canceled = list("42", "?status=CANCELED");
        assertThat(canceled.content()).extracting(OrderSummary::orderId).containsExactly(second);
        assertThat(canceled.totalElements()).isEqualTo(1);
    }

    @Test
    @DisplayName("주문이 없는 회원은 빈 목록을 받는다")
    void returnsEmptyListForMemberWithoutOrders() {
        var result = list("44", "");

        assertThat(result.content()).isEmpty();
        assertThat(result.totalElements()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"?status=UNKNOWN", "?page=-1", "?page=2147483647", "?size=0", "?size=101", "?size=abc"})
    @DisplayName("잘못된 주문 상태 또는 페이지 값은 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidSearch(String query) {
        assertProblem(request("42", query), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc"})
    @DisplayName("유효하지 않은 사용자 ID는 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidUserId(String userId) {
        assertProblem(request(userId, ""), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("사용자 헤더가 없으면 400과 입력 오류 코드를 반환한다")
    void rejectsMissingUserHeaders() {
        assertProblem(client.get().uri("/api/v1/orders").exchange(), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("OpenAPI에 내 주문 목록 조회의 사용자 헤더, 검색 조건, 목록 항목 스키마와 성공·오류 응답을 문서화한다")
    void documentsOrderList() {
        var response = client.get().uri("/v3/api-docs").exchange();
        var document =
                assertThat(RestTestClientResponse.from(response)).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/orders'].get";

        document.extractingPath(operation + ".operationId").isEqualTo("listOrders");
        document.extractingPath(operation + ".parameters[?(@.in == 'header')].name")
                .asArray()
                .containsExactly("User-Id");
        for (var parameter : List.of("status", "page", "size")) {
            document.hasPath(operation + ".parameters[?(@.name == '" + parameter + "')]");
        }
        document.extractingPath("$.components.schemas.PageResponseListOrdersResponse.properties.content.items['$ref']")
                .isEqualTo("#/components/schemas/ListOrdersResponse");
        document.hasPath("$.components.schemas.ListOrdersResponse.properties.totalAmount");
        document.hasPath(operation + ".responses['200'].content['application/json'].schema");
        document.hasPath(operation + ".responses['400'].content['application/json'].schema");
    }

    private OrderPage list(String memberId, String query) {
        var result = request(memberId, query).returnResult(bodyOf(OrderPage.class));

        assertThat(RestTestClientResponse.from(result))
                .hasStatusOk()
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        var page = result.getResponseBody().data();
        assertThat(page).isNotNull();
        return page;
    }

    private RestTestClient.ResponseSpec request(String memberId, String query) {
        return client.get()
                .uri("/api/v1/orders" + query)
                .header("User-Id", memberId)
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

    private record OrderPage(
            List<OrderSummary> content,
            int currentPage,
            int totalPages,
            long totalElements,
            int size,
            boolean hasNext,
            boolean hasPrevious) {}

    private record OrderSummary(long orderId, String status, BigDecimal totalAmount, Instant orderedAt) {}
}
