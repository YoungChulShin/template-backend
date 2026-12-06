package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.bootstrap.api.testsupport.HttpIntegrationTest;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@DisplayName("상품 판매 상태 HTTP 통합 테스트")
class ProductSaleStatusIntegrationTest extends HttpIntegrationTest {
    @Autowired
    private JdbcClient jdbc;

    @Test
    @DisplayName("상품 판매를 중지하고 다시 재개할 수 있으며 동일한 요청을 반복해도 성공한다")
    void stopsAndResumesProductSale() {
        var productId = registerProduct();

        assertThat(RestTestClientResponse.from(changeStatus(productId, "stop-sale")))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(readProduct(productId))
                .isEqualTo(new StoredProduct("텀블러", new BigDecimal("12500.50"), 20, "STOPPED"));
        assertThat(RestTestClientResponse.from(changeStatus(productId, "stop-sale")))
                .hasStatus(HttpStatus.NO_CONTENT);

        assertThat(RestTestClientResponse.from(changeStatus(productId, "resume-sale")))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(RestTestClientResponse.from(changeStatus(productId, "resume-sale")))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(readProduct(productId))
                .isEqualTo(new StoredProduct("텀블러", new BigDecimal("12500.50"), 20, "ON_SALE"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"stop-sale", "resume-sale"})
    @DisplayName("유효하지 않은 상품 ID는 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidProductId(String action) {
        assertProblem(changeStatus(0L, action), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @ParameterizedTest
    @ValueSource(strings = {"stop-sale", "resume-sale"})
    @DisplayName("없는 상품의 판매 상태를 바꾸면 404와 상품 없음 코드를 반환한다")
    void returnsNotFound(String action) {
        assertProblem(changeStatus(Long.MAX_VALUE, action), HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND");
    }

    @ParameterizedTest
    @CsvSource({"stop-sale, stopProductSale", "resume-sale, resumeProductSale"})
    @DisplayName("OpenAPI에 판매 중지와 재개 응답을 문서화한다")
    void documentsSaleStatusChange(String action, String operationId) {
        var response =
                RestTestClientResponse.from(client.get().uri("/v3/api-docs").exchange());
        var document = assertThat(response).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/products/{productId}/" + action + "'].post";

        document.extractingPath(operation + ".operationId").isEqualTo(operationId);
        document.hasPath(operation + ".responses['204']");
        document.hasPath(operation + ".responses['400'].content['application/problem+json'].schema");
        document.hasPath(operation + ".responses['404'].content['application/problem+json'].schema");
    }

    private long registerProduct() {
        var result = client.post()
                .uri("/api/v1/products")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"name":"텀블러","price":12500.50,"stockQuantity":20}
                        """)
                .exchange()
                .returnResult(RegistrationResponse.class);

        assertThat(RestTestClientResponse.from(result)).hasStatus(HttpStatus.CREATED);
        var body = result.getResponseBody();
        assertThat(body).isNotNull();
        return body.id();
    }

    private RestTestClient.ResponseSpec changeStatus(long productId, String action) {
        return client.post()
                .uri("/api/v1/products/{productId}/{action}", productId, action)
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

    private StoredProduct readProduct(long id) {
        return jdbc.sql("SELECT name, price, stock_quantity, sale_status FROM products WHERE id = :id")
                .param("id", id)
                .query(StoredProduct.class)
                .single();
    }

    private record RegistrationResponse(long id) {}

    private record StoredProduct(String name, BigDecimal price, int stockQuantity, String saleStatus) {}
}
