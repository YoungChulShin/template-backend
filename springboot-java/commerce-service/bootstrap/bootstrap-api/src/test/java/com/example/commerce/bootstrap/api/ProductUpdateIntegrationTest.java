package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductPage;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.port.in.product.ProductFinder;
import com.example.commerce.application.port.out.product.ProductSnapshot;
import com.example.commerce.application.service.product.ProductQueryService;
import com.example.commerce.bootstrap.api.testsupport.ProductHttpIntegrationTest;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@DisplayName("상품 정보 수정 HTTP 통합 테스트")
@Import(ProductUpdateIntegrationTest.ConcurrentReadsConfiguration.class)
class ProductUpdateIntegrationTest extends ProductHttpIntegrationTest {
    @Autowired
    private ConcurrentProductFinder concurrentProductFinder;

    @Test
    @DisplayName("상품 이름과 가격을 수정하면 200과 수정된 정보를 반환한다")
    void updatesProductInfo() {
        var productId = registerProduct();

        var result = update(productId, """
                {"name":"보온 텀블러","price":11000.500}
                """).returnResult(UpdateResponse.class);

        assertThat(RestTestClientResponse.from(result))
                .hasStatusOk()
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        var body = result.getResponseBody();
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

    @Test
    @DisplayName("같은 버전을 수정한 두 요청 중 하나만 성공하고 다른 요청은 409를 반환한다")
    void rejectsConcurrentUpdate() throws Exception {
        var productId = registerProduct();
        concurrentProductFinder.barriers.put(productId, new CyclicBarrier(2));

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> update(productId, """
                    {"name":"보온 텀블러","price":11000}
                    """).returnResult(String.class));
            var second = executor.submit(() -> update(productId, """
                    {"name":"대용량 텀블러","price":15000}
                    """).returnResult(String.class));
            var results = List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));

            assertThat(results).extracting(result -> result.getStatus().value()).containsExactlyInAnyOrder(200, 409);
            var conflict = results.stream()
                    .filter(result -> result.getStatus().value() == 409)
                    .findFirst()
                    .orElseThrow();
            assertThat(RestTestClientResponse.from(conflict))
                    .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                    .bodyJson()
                    .extractingPath("$.code")
                    .isEqualTo("PRODUCT_CONCURRENT_MODIFICATION");
            concurrentProductFinder.barriers.remove(productId);

            var winnerName = results.getFirst().getStatus().value() == 200 ? "보온 텀블러" : "대용량 텀블러";
            assertThat(readProduct(productId).name()).isEqualTo(winnerName);
        } finally {
            concurrentProductFinder.barriers.remove(productId);
        }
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
        var operation = "$.paths['/api/v1/products/{productId}'].patch";

        document.extractingPath(operation + ".operationId").isEqualTo("updateProductInfo");
        document.hasPath(operation + ".responses['200'].content['application/json'].schema");
        document.hasPath(operation + ".responses['400'].content['application/problem+json'].schema");
        document.hasPath(operation + ".responses['404'].content['application/problem+json'].schema");
        document.hasPath(operation + ".responses['409'].content['application/problem+json'].schema");
        document.hasPath("$.paths['/api/v1/products/{productId}/stop-sale'].post.responses['409']");
        document.hasPath("$.paths['/api/v1/products/{productId}/resume-sale'].post.responses['409']");
    }

    private RestTestClient.ResponseSpec update(Object productId, String requestBody) {
        return client.patch()
                .uri("/api/v1/products/{productId}", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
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

    private record UpdateResponse(long id, String name, BigDecimal price) {}

    @TestConfiguration
    static class ConcurrentReadsConfiguration {
        @Bean
        @Primary
        ConcurrentProductFinder concurrentProductFinder(ProductQueryService productQueryService) {
            return new ConcurrentProductFinder(productQueryService);
        }
    }

    static final class ConcurrentProductFinder implements ProductFinder {
        private final ProductFinder delegate;
        private final ConcurrentHashMap<Long, CyclicBarrier> barriers = new ConcurrentHashMap<>();

        ConcurrentProductFinder(ProductFinder delegate) {
            this.delegate = delegate;
        }

        @Override
        public Product find(Long productId) {
            return delegate.find(productId);
        }

        @Override
        public ProductSnapshot findForChange(Long productId) {
            var snapshot = delegate.findForChange(productId);
            var barrier = barriers.get(productId);
            if (barrier != null) {
                awaitBothReads(barrier);
            }

            return snapshot;
        }

        @Override
        public ProductPage findAll(ProductSearch search) {
            return delegate.findAll(search);
        }

        private void awaitBothReads(CyclicBarrier barrier) {
            try {
                barrier.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("동시 상품 조회가 중단되었습니다.", exception);
            } catch (BrokenBarrierException | TimeoutException exception) {
                throw new IllegalStateException("두 상품 조회가 모두 완료되지 않았습니다.", exception);
            }
        }
    }
}
