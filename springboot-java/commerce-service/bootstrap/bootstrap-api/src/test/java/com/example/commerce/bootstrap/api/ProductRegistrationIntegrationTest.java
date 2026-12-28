package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.example.commerce.bootstrap.api.testsupport.ProductHttpIntegrationTest;
import java.math.BigDecimal;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@DisplayName("상품 등록 HTTP 통합 테스트")
class ProductRegistrationIntegrationTest extends ProductHttpIntegrationTest {
    @ParameterizedTest
    @CsvSource({
        "POST, /api/v1/products, 405, METHOD_NOT_ALLOWED",
        "PATCH, /api/v1/products/1, 405, METHOD_NOT_ALLOWED",
        "DELETE, /api/v1/products/1, 405, METHOD_NOT_ALLOWED",
        "POST, /api/v1/products/1/stop-sale, 404, RESOURCE_NOT_FOUND",
        "POST, /api/v1/products/1/resume-sale, 404, RESOURCE_NOT_FOUND",
        "POST, /api/v1/orders/1/ship, 404, RESOURCE_NOT_FOUND",
        "POST, /api/v1/orders/1/deliver, 404, RESOURCE_NOT_FOUND"
    })
    @DisplayName("운영자 기능은 고객용 주소로 쓸 수 없다")
    void rejectsAdminActionsOnCustomerPaths(HttpMethod method, String uri, int status, String code) {
        var result = client.method(method)
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"컵\",\"price\":1,\"stockQuantity\":1}")
                .exchange();

        assertThat(RestTestClientResponse.from(result))
                .hasStatus(status)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo(code);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"name\":123,\"price\":1,\"stockQuantity\":1}",
                "{\"name\":true,\"price\":1,\"stockQuantity\":1}",
                "{\"name\":\"컵\",\"price\":\"1\",\"stockQuantity\":1}",
                "{\"name\":\"컵\",\"price\":1,\"stockQuantity\":\"1\"}",
                "{\"name\":\"컵\",\"name\":\"머그컵\",\"price\":1,\"stockQuantity\":1}"
            })
    @DisplayName("값의 타입이 명세와 다르거나 같은 이름이 두 번 나오면 400을 반환한다")
    void rejectsMismatchedTypesAndDuplicateNames(String body) {
        var result = client.post()
                .uri("/api/v1/admin/products")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange();

        assertThat(RestTestClientResponse.from(result))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo("INVALID_REQUEST");
    }

    @Autowired
    private JdbcClient jdbc;

    @ParameterizedTest
    @CsvSource({"12500.500, 20", "0, 0", "99999999999999999.99, 1"})
    @DisplayName("유효한 상품 등록은 201과 상품 ID를 반환하고 금액을 정확히 저장한다")
    void registersProduct(String price, int stockQuantity) {
        var result = register("""
                {"name":"텀블러","price":%s,"stockQuantity":%d}
                """.formatted(price, stockQuantity)).returnResult(bodyOf(RegistrationResponse.class));

        assertThat(RestTestClientResponse.from(result))
                .hasStatus(HttpStatus.CREATED)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        var response = result.getResponseBody().data();
        assertThat(response).isNotNull();
        assertThat(response.id()).isPositive();

        var stored = readProduct(response.id());

        assertThat(stored.name()).isEqualTo("텀블러");
        assertThat(stored.price()).isEqualByComparingTo(new BigDecimal(price));
        assertThat(stored.stockQuantity()).isEqualTo(stockQuantity);
        assertThat(stored.saleStatus()).isEqualTo("ON_SALE");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidProductRequests")
    @DisplayName("잘못된 상품 등록은 400과 입력 오류 코드를 반환하고 저장하지 않는다")
    void rejectsInvalidRequestWithoutSaving(String description, String requestBody) {
        var countBefore = countProducts();

        var response = RestTestClientResponse.from(register(requestBody));

        assertThat(response)
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo("INVALID_REQUEST");
        assertThat(countProducts()).isEqualTo(countBefore);
    }

    @Test
    @DisplayName("OpenAPI에 상품 등록 응답과 가격 저장 제약을 문서화한다")
    void documentsProductRegistration() {
        var response =
                RestTestClientResponse.from(client.get().uri("/v3/api-docs").exchange());
        var document = assertThat(response).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/admin/products'].post";

        document.extractingPath(operation + ".operationId").isEqualTo("registerProduct");
        document.hasPath(operation + ".responses['201'].content['application/json'].schema");
        document.hasPath(operation + ".responses['400'].content['application/json'].schema");
        document.extractingPath("$.components.schemas.RegisterProductRequest.properties.price.multipleOf")
                .isEqualTo(0.01);
    }

    private static Stream<Arguments> invalidProductRequests() {
        return Stream.of(
                arguments("상품 이름 누락", """
                        {"price":1000,"stockQuantity":1}
                        """),
                arguments("상품 이름 길이 초과", """
                        {"name":"%s","price":1000,"stockQuantity":1}
                        """.formatted("가".repeat(256))),
                arguments("가격이 음수", """
                        {"name":"텀블러","price":-1,"stockQuantity":1}
                        """),
                arguments("가격 소수 자릿수 초과", """
                        {"name":"텀블러","price":0.001,"stockQuantity":1}
                        """),
                arguments("상품 가격 범위 초과", """
                        {"name":"텀블러","price":100000000000000000.00,"stockQuantity":1}
                        """),
                arguments("재고 누락", """
                        {"name":"텀블러","price":1000}
                        """),
                arguments("재고가 음수", """
                        {"name":"텀블러","price":1000,"stockQuantity":-1}
                        """),
                arguments("재고에 소수 입력", """
                        {"name":"텀블러","price":1000,"stockQuantity":1.5}
                        """));
    }

    private long countProducts() {
        return jdbc.sql("SELECT COUNT(*) FROM products").query(Long.class).single();
    }

    private RestTestClient.ResponseSpec register(String requestBody) {
        return client.post()
                .uri("/api/v1/admin/products")
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
                .exchange();
    }

    private record RegistrationResponse(long id) {}
}
