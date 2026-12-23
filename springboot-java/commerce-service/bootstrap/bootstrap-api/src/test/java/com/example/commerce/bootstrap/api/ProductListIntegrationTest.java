package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.bootstrap.api.testsupport.ProductHttpIntegrationTest;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@DisplayName("상품 목록 조회 HTTP 통합 테스트")
class ProductListIntegrationTest extends ProductHttpIntegrationTest {
    @Test
    @DisplayName("상품을 ID 순서로 페이지 조회하고 판매 상태로 필터링할 수 있다")
    void listsProductsWithPaginationAndStatusFilter() {
        var first = registerProduct();
        var second = registerProduct();
        var third = registerProduct();
        assertThat(list("?saleStatus=ON_SALE").items())
                .extracting(ProductDetails::id)
                .containsExactly(first, second, third);

        var stopped = client.post()
                .uri("/api/v1/products/{productId}/stop-sale", second)
                .exchange();
        assertThat(RestTestClientResponse.from(stopped)).hasStatus(HttpStatus.NO_CONTENT);

        var all = list("");
        assertThat(all.items()).extracting(ProductDetails::id).containsExactly(first, second, third);
        assertThat(all.page()).isZero();
        assertThat(all.size()).isEqualTo(20);
        assertThat(all.totalElements()).isEqualTo(3);

        assertThat(list("?saleStatus=ON_SALE").items())
                .extracting(ProductDetails::id)
                .containsExactly(first, third);
        var onSale = list("?saleStatus=ON_SALE&page=1&size=1");
        assertThat(onSale.items()).extracting(ProductDetails::id).containsExactly(third);
        assertThat(onSale.page()).isEqualTo(1);
        assertThat(onSale.size()).isEqualTo(1);
        assertThat(onSale.totalElements()).isEqualTo(2);

        var stoppedOnly = list("?saleStatus=STOPPED");
        assertThat(stoppedOnly.items()).extracting(ProductDetails::id).containsExactly(second);
        assertThat(stoppedOnly.totalElements()).isEqualTo(1);

        var empty = list("?saleStatus=STOPPED&page=1&size=1");
        assertThat(empty.items()).isEmpty();
        assertThat(empty.totalElements()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"?saleStatus=UNKNOWN", "?page=-1", "?page=2147483647", "?size=0", "?size=101", "?size=abc"})
    @DisplayName("잘못된 페이지 또는 판매 상태는 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidSearch(String query) {
        var result = client.get().uri("/api/v1/products" + query).exchange();

        assertThat(RestTestClientResponse.from(result))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("INVALID_REQUEST");
    }

    @Test
    @DisplayName("OpenAPI에 상품 목록의 판매 상태와 페이지 조회를 문서화한다")
    void documentsProductList() {
        var response =
                RestTestClientResponse.from(client.get().uri("/v3/api-docs").exchange());
        var document = assertThat(response).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/products'].get";

        document.extractingPath(operation + ".operationId").isEqualTo("listProducts");
        document.extractingPath("$.components.schemas.ListProductsResponse.properties.items.items['$ref']")
                .isEqualTo("#/components/schemas/ListProductsResponseItem");
        document.hasPath("$.components.schemas.ListProductsResponseItem.properties.stockQuantity");
        document.hasPath(operation + ".responses['200'].content['application/json'].schema");
        document.hasPath(operation + ".responses['400'].content['application/problem+json'].schema");
        document.hasPath(operation + ".parameters[?(@.name == 'saleStatus')]");
        document.hasPath(operation + ".parameters[?(@.name == 'page')]");
        document.hasPath(operation + ".parameters[?(@.name == 'size')]");
    }

    private ListResponse list(String query) {
        var result = client.get().uri("/api/v1/products" + query).exchange().returnResult(ListResponse.class);

        assertThat(RestTestClientResponse.from(result))
                .hasStatusOk()
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        var response = result.getResponseBody();
        assertThat(response).isNotNull();
        return response;
    }

    private record ListResponse(List<ProductDetails> items, int page, int size, long totalElements) {}
}
