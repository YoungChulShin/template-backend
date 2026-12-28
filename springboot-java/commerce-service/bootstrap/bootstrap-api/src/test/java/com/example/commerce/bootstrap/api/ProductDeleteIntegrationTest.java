package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.application.port.out.member.Member;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.bootstrap.api.testsupport.OrderHttpIntegrationTest;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@Import(ProductDeleteIntegrationTest.TestAdapters.class)
@DisplayName("상품 삭제 HTTP 통합 테스트")
class ProductDeleteIntegrationTest extends OrderHttpIntegrationTest {
    @Autowired
    @Qualifier("writerDataSource")
    private DataSource writer;

    @Test
    @DisplayName("상품을 삭제하면 캐시한 상세를 포함해 조회할 수 없고, 수정·판매 상태 변경·삭제도 상품 없음으로 거부한다")
    void hidesDeletedProduct() {
        var productId = registerProduct();
        readProduct(productId);

        assertThat(RestTestClientResponse.from(delete(productId)))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .isStrictlyEqualTo("{\"success\":true,\"data\":null,\"error\":null}");

        assertNotFound(client.get().uri("/api/v1/products/{productId}", productId));
        assertNotFound(client.patch()
                .uri("/api/v1/admin/products/{productId}", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"컵\",\"price\":1}"));
        assertNotFound(client.post().uri("/api/v1/admin/products/{productId}/stop-sale", productId));
        assertNotFound(client.post().uri("/api/v1/admin/products/{productId}/resume-sale", productId));
        assertNotFound(client.delete().uri("/api/v1/admin/products/{productId}", productId));
    }

    @Test
    @DisplayName("삭제한 상품은 목록과 판매 상태로 거른 목록에서 빠지고 다른 상품은 그대로 보인다")
    void excludesDeletedProductFromList() {
        var previous = registerProduct();
        var deleted = registerProduct();
        var remaining = registerProduct();

        delete(deleted);

        for (var filter : List.of("", "&saleStatus=ON_SALE")) {
            var result = client.get()
                    .uri("/api/v1/products?size=2&lastProductId=" + previous + filter)
                    .exchange();
            assertThat(RestTestClientResponse.from(result))
                    .hasStatusOk()
                    .bodyJson()
                    .extractingPath("$.data.content[*].id")
                    .asArray()
                    .containsExactly((int) remaining);
        }
    }

    @Test
    @DisplayName("주문한 뒤 상품을 삭제해도 주문을 조회하고 취소할 수 있으며, 취소하면 재고를 복원하고 삭제 상태는 유지한다")
    void cancelsOrderOfDeletedProduct() {
        var productId = registerProduct();
        var orderId = saveOrder(42L, productId);
        delete(productId);

        var found = client.get()
                .uri("/api/v1/orders/{orderId}", orderId)
                .header("User-Id", "42")
                .exchange();
        assertThat(RestTestClientResponse.from(found))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.data.items[0].productName")
                .isEqualTo("텀블러");
        var canceled = client.post()
                .uri("/api/v1/orders/{orderId}/cancel", orderId)
                .header("User-Id", "42")
                .exchange();
        assertThat(RestTestClientResponse.from(canceled)).hasStatusOk();

        assertDeletedRow(productId, 23);
    }

    @Test
    @DisplayName("같은 상품을 동시에 삭제하면 한 요청만 성공한다")
    void deletesOnlyOnce() throws Exception {
        var productId = registerProduct();
        Callable<Integer> request =
                () -> delete(productId).returnResult(String.class).getStatus().value();

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var statuses = executor.invokeAll(List.of(request, request, request, request)).stream()
                    .map(Future::resultNow)
                    .toList();

            assertThat(statuses).containsExactlyInAnyOrder(200, 404, 404, 404);
        }
        assertDeletedRow(productId, 20);
    }

    @Test
    @DisplayName("유효하지 않은 상품 ID는 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidProductId() {
        assertError(delete(0L), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    private void assertDeletedRow(long productId, int stockQuantity) {
        var row = JdbcClient.create(writer)
                .sql("SELECT stock_quantity, entity_status FROM products WHERE id = ?")
                .param(productId)
                .query()
                .singleRow();

        assertThat(row).containsEntry("stock_quantity", stockQuantity).containsEntry("entity_status", "DELETED");
    }

    private RestTestClient.ResponseSpec delete(long productId) {
        return client.delete()
                .uri("/api/v1/admin/products/{productId}", productId)
                .exchange();
    }

    private static void assertNotFound(RestTestClient.RequestHeadersSpec<?> request) {
        assertError(request.exchange(), HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND");
    }

    private static void assertError(RestTestClient.ResponseSpec result, HttpStatus status, String code) {
        assertThat(RestTestClientResponse.from(result))
                .hasStatus(status)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo(code);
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
