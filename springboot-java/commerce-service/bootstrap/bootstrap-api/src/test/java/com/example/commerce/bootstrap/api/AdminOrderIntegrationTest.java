package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.application.port.out.member.Member;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.bootstrap.api.testsupport.OrderHttpIntegrationTest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@Import(AdminOrderIntegrationTest.TestAdapters.class)
@DisplayName("운영자 주문 조회 HTTP 통합 테스트")
class AdminOrderIntegrationTest extends OrderHttpIntegrationTest {
    @Test
    @DisplayName("모든 회원의 주문을 최신순으로 조회하고 마지막으로 받은 주문 다음부터 이어서 조회한다")
    void listsOrdersOfAllMembers() {
        var productId = registerProduct();
        var first = saveOrder(42L, productId);
        var second = saveOrder(43L, productId);
        var third = saveOrder(44L, productId);

        var firstPage = list("size=2");
        var secondPage = list("size=1&lastOrderId=" + second);

        assertThat(firstPage.content()).extracting(OrderRow::orderId).containsExactly(third, second);
        assertThat(firstPage.content()).extracting(OrderRow::memberId).containsExactly(44L, 43L);
        assertThat(firstPage.content().getFirst().totalAmount()).isEqualByComparingTo("37501.50");
        assertThat(firstPage.hasNext()).isTrue();
        assertThat(secondPage.content()).extracting(OrderRow::orderId).containsExactly(first);
    }

    @Test
    @DisplayName("마지막 주문까지 조회하면 다음이 없다고 알려 주고, 그다음은 빈 목록을 반환한다")
    void endsWithoutNext() {
        var productId = registerProduct();
        saveOrder(42L, productId);
        saveOrder(42L, productId);
        var all = list("size=100");

        assertThat(all.hasNext()).isFalse();
        var last = all.content().getLast().orderId();
        assertThat(list("size=" + all.content().size()).hasNext()).isFalse();
        assertThat(list("lastOrderId=" + last)).isEqualTo(new Orders(List.of(), false));
    }

    @Test
    @DisplayName("주문 상태로 거르면 발송한 주문은 주문 완료 목록에서 빠지고 배송 중 목록에 나온다")
    void filtersByStatus() {
        var productId = registerProduct();
        var ordered = saveOrder(42L, productId);
        var shipped = saveOrder(42L, productId);
        client.post().uri("/api/v1/admin/orders/{orderId}/ship", shipped).exchange();

        assertThat(list("status=ORDERED").content())
                .extracting(OrderRow::orderId)
                .contains(ordered)
                .doesNotContain(shipped);
        assertThat(list("status=SHIPPING").content())
                .extracting(OrderRow::orderId)
                .contains(shipped)
                .doesNotContain(ordered);
    }

    @Test
    @DisplayName("회원을 밝히지 않아도 다른 회원의 주문 상세를 조회한다")
    void findsAnyOrder() {
        var orderId = saveOrder(43L, registerProduct());

        var body = assertThat(RestTestClientResponse.from(client.get()
                        .uri("/api/v1/admin/orders/{orderId}", orderId)
                        .exchange()))
                .hasStatusOk()
                .bodyJson();
        body.extractingPath("$.data.memberId").isEqualTo(43);
        body.extractingPath("$.data.items[0].productName").isEqualTo("텀블러");
    }

    @Test
    @DisplayName("없는 주문의 상세를 조회하면 404와 주문 없음 코드를 반환한다")
    void returnsNotFound() {
        assertThat(RestTestClientResponse.from(client.get()
                        .uri("/api/v1/admin/orders/{orderId}", Long.MAX_VALUE)
                        .exchange()))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo("ORDER_NOT_FOUND");
    }

    @ParameterizedTest
    @ValueSource(strings = {"?size=0", "?size=101", "?lastOrderId=0", "?status=UNKNOWN", "/0"})
    @DisplayName("조회 조건이 잘못되면 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidRequest(String suffix) {
        assertThat(RestTestClientResponse.from(
                        client.get().uri("/api/v1/admin/orders" + suffix).exchange()))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo("INVALID_REQUEST");
    }

    private Orders list(String query) {
        var result =
                client.get().uri("/api/v1/admin/orders?" + query).exchange().returnResult(bodyOf(Orders.class));

        assertThat(result.getStatus()).isEqualTo(HttpStatus.OK);
        return result.getResponseBody().data();
    }

    private record Orders(List<OrderRow> content, boolean hasNext) {}

    private record OrderRow(long orderId, long memberId, String status, BigDecimal totalAmount) {}

    @TestConfiguration
    static class TestAdapters {
        @Bean
        @Primary
        MemberClient fakeMemberClient() {
            return memberId -> Optional.of(new Member(memberId, "01012345678"));
        }
    }
}
