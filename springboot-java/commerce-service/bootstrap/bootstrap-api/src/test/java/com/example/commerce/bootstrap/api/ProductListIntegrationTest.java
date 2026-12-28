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
    @DisplayName("상품을 ID 순서로 나누어 조회하고, 다음 상품이 있는지 확인하고, 판매 상태로 필터링할 수 있다")
    void listsProductsInSlicesWithStatusFilter() {
        var first = registerProduct();
        var second = registerProduct();
        var third = registerProduct();
        assertThat(list("?saleStatus=ON_SALE").content())
                .extracting(ProductDetails::id)
                .containsExactly(first, second, third);

        stopSale(second);

        var all = list("");
        assertThat(all.content()).extracting(ProductDetails::id).containsExactly(first, second, third);
        assertThat(all.hasNext()).isFalse();

        assertThat(list("?saleStatus=ON_SALE").content())
                .extracting(ProductDetails::id)
                .containsExactly(first, third);

        var firstSlice = list("?saleStatus=ON_SALE&size=1");
        assertThat(firstSlice.content()).extracting(ProductDetails::id).containsExactly(first);
        assertThat(firstSlice.hasNext()).isTrue();

        // 이어서 조회하는 사이 앞의 상품이 목록에서 빠져도 다음 상품을 건너뛰지 않는다.
        stopSale(first);
        var lastSlice = list("?saleStatus=ON_SALE&size=1&lastProductId=" + first);
        assertThat(lastSlice.content()).extracting(ProductDetails::id).containsExactly(third);
        assertThat(lastSlice.hasNext()).isFalse();

        assertThat(list("?lastProductId=" + first).content())
                .extracting(ProductDetails::id)
                .containsExactly(second, third);
        assertThat(list("?saleStatus=STOPPED").content())
                .extracting(ProductDetails::id)
                .containsExactly(first, second);
        var empty = list("?lastProductId=" + third);
        assertThat(empty.content()).isEmpty();
        assertThat(empty.hasNext()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "?saleStatus=UNKNOWN",
                "?lastProductId=0",
                "?lastProductId=-1",
                "?lastProductId=abc",
                "?size=0",
                "?size=101",
                "?size=abc"
            })
    @DisplayName("잘못된 판매 상태, 마지막 상품 ID 또는 조회 개수는 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidSearch(String query) {
        var result = client.get().uri("/api/v1/products" + query).exchange();

        assertThat(RestTestClientResponse.from(result))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo("INVALID_REQUEST");
    }

    @Test
    @DisplayName("OpenAPI에 상품 목록의 판매 상태와 이어서 조회하는 조건을 문서화한다")
    void documentsProductList() {
        var response =
                RestTestClientResponse.from(client.get().uri("/v3/api-docs").exchange());
        var document = assertThat(response).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/products'].get";

        document.extractingPath(operation + ".operationId").isEqualTo("listProducts");
        document.extractingPath(
                        "$.components.schemas.SliceResponseListProductsResponse.properties.content.items['$ref']")
                .isEqualTo("#/components/schemas/ListProductsResponse");
        document.hasPath("$.components.schemas.ListProductsResponse.properties.stockQuantity");
        document.hasPath(operation + ".responses['200'].content['application/json'].schema");
        document.hasPath(operation + ".responses['400'].content['application/json'].schema");
        document.hasPath(operation + ".parameters[?(@.name == 'saleStatus')]");
        document.hasPath(operation + ".parameters[?(@.name == 'lastProductId')]");
        document.hasPath(operation + ".parameters[?(@.name == 'size')]");
    }

    private void stopSale(long productId) {
        var result = client.post()
                .uri("/api/v1/admin/products/{productId}/stop-sale", productId)
                .exchange();

        assertThat(RestTestClientResponse.from(result)).hasStatusOk();
    }

    private ListResponse list(String query) {
        var result = client.get().uri("/api/v1/products" + query).exchange().returnResult(bodyOf(ListResponse.class));

        assertThat(RestTestClientResponse.from(result))
                .hasStatusOk()
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        var response = result.getResponseBody().data();
        assertThat(response).isNotNull();
        return response;
    }

    private record ListResponse(List<ProductDetails> content, boolean hasNext) {}
}
