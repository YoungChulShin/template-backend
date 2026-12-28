package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.bootstrap.api.testsupport.ProductHttpIntegrationTest;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@DisplayName("상품 정보 수정 HTTP 통합 테스트")
class ProductUpdateIntegrationTest extends ProductHttpIntegrationTest {
    @Test
    @DisplayName("가격을 문자열로 보내면 400으로 거부하고 상품을 바꾸지 않는다")
    void rejectsQuotedPrice() {
        var productId = registerProduct();

        var result = client.patch()
                .uri("/api/v1/admin/products/{productId}", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"컵\",\"price\":\"1\"}")
                .exchange();

        assertThat(RestTestClientResponse.from(result)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(readProduct(productId).name()).isEqualTo("텀블러");
    }

    @Test
    @DisplayName("상품 이름과 가격을 수정하면 200과 수정된 정보를 반환한다")
    void updatesProductInfo() {
        var productId = registerProduct();

        var result = update(productId, """
                {"name":"보온 텀블러","price":11000.500}
                """).returnResult(bodyOf(UpdateResponse.class));

        assertThat(RestTestClientResponse.from(result))
                .hasStatusOk()
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        var body = result.getResponseBody().data();
        assertThat(body).isNotNull();
        assertThat(body.id()).isEqualTo(productId);
        assertThat(body.name()).isEqualTo("보온 텀블러");
        assertThat(body.price()).isEqualByComparingTo("11000.50");

        var product = readProduct(productId);
        assertThat(product.name()).isEqualTo("보온 텀블러");
        assertThat(product.price()).isEqualByComparingTo("11000.50");
        assertThat(product.stockQuantity()).isEqualTo(20);
        assertThat(product.saleStatus()).isEqualTo("ON_SALE");
    }

    @Test
    @DisplayName("등록되지 않은 상품의 정보를 수정하면 404와 상품 없음 오류 코드를 반환한다")
    void returnsNotFound() {
        assertProblem(update(Long.MAX_VALUE, """
                {"name":"보온 텀블러","price":11000}
                """), HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"price\":11000}", "{\"name\":\"보온 텀블러\"}", "{\"name\":\"보온 텀블러\",\"price\":0.001}"})
    @DisplayName("수정할 이름이나 가격이 유효하지 않으면 400을 반환하고 기존 정보를 유지한다")
    void rejectsInvalidUpdate(String requestBody) {
        var productId = registerProduct();
        var original = readProduct(productId);

        assertProblem(update(productId, requestBody), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
        assertThat(readProduct(productId)).isEqualTo(original);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc"})
    @DisplayName("상품 ID가 유효한 양의 정수가 아니면 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidProductId(String productId) {
        assertProblem(update(productId, """
                {"name":"보온 텀블러","price":11000}
                """), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("OpenAPI에 상품 정보 수정의 성공과 오류 응답을 문서화한다")
    void documentsProductUpdate() {
        var response =
                RestTestClientResponse.from(client.get().uri("/v3/api-docs").exchange());
        var document = assertThat(response).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/admin/products/{productId}'].patch";

        document.extractingPath(operation + ".operationId").isEqualTo("updateProductInfo");
        document.hasPath(operation + ".responses['200'].content['application/json'].schema");
        document.hasPath(operation + ".responses['400'].content['application/json'].schema");
        document.hasPath(operation + ".responses['404'].content['application/json'].schema");
    }

    private RestTestClient.ResponseSpec update(Object productId, String requestBody) {
        return client.patch()
                .uri("/api/v1/admin/products/{productId}", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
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

    private record UpdateResponse(long id, String name, BigDecimal price) {}
}
