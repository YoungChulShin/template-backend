package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.bootstrap.api.testsupport.ProductHttpIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@DisplayName("상품 상세 조회 HTTP 통합 테스트")
class ProductLookupIntegrationTest extends ProductHttpIntegrationTest {
    @Test
    @DisplayName("등록된 상품의 이름, 가격, 재고와 판매 상태를 조회할 수 있다")
    void findsProductById() {
        var product = readProduct(registerProduct());

        assertThat(product.name()).isEqualTo("텀블러");
        assertThat(product.price()).isEqualByComparingTo("12500.50");
        assertThat(product.stockQuantity()).isEqualTo(20);
        assertThat(product.saleStatus()).isEqualTo("ON_SALE");
    }

    @Test
    @DisplayName("존재하지 않는 상품은 404와 상품 없음 코드를 반환한다")
    void returnsNotFound() {
        assertLookupError(Long.MAX_VALUE, HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc"})
    @DisplayName("유효하지 않은 상품 ID는 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidId(String id) {
        assertLookupError(id, HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("OpenAPI에 상품 상세 조회의 성공과 오류 응답을 문서화한다")
    void documentsProductLookup() {
        var response =
                RestTestClientResponse.from(client.get().uri("/v3/api-docs").exchange());
        var document = assertThat(response).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/products/{productId}'].get";

        document.extractingPath(operation + ".operationId").isEqualTo("findProduct");
        document.hasPath(operation + ".responses['200'].content['application/json'].schema");
        document.hasPath(operation + ".responses['400'].content['application/problem+json'].schema");
        document.hasPath(operation + ".responses['404'].content['application/problem+json'].schema");
    }

    private void assertLookupError(Object productId, HttpStatus status, String code) {
        var result = client.get().uri("/api/v1/products/{productId}", productId).exchange();

        assertThat(RestTestClientResponse.from(result))
                .hasStatus(status)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo(code);
    }
}
