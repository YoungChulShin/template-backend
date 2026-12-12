package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.bootstrap.api.testsupport.ProductHttpIntegrationTest;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;

@TestPropertySource(
        properties = {
            "commerce.cache.products.enabled=true",
            "spring.data.redis.connect-timeout=500ms",
            "spring.data.redis.timeout=500ms"
        })
@DisplayName("상품 목록 Redis 캐시")
class ProductListCacheIntegrationTest extends ProductHttpIntegrationTest {
    @Container
    private static final GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void configureRedis(DynamicPropertyRegistry properties) {
        properties.add("spring.data.redis.host", redis::getHost);
        properties.add("spring.data.redis.port", redis::getFirstMappedPort);
    }

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    @DisplayName("목록을 Redis에서 읽고 상품 변경이 커밋되면 캐시를 무효화한다")
    void cachesAndInvalidatesProductLists() {
        var productId = registerProduct();
        assertThat(listOnSale())
                .singleElement()
                .satisfies(product -> assertThat(product.name()).isEqualTo("텀블러"));
        assertThat(redisTemplate.keys("commerce:product-list:v1:page:*"))
                .singleElement()
                .satisfies(key -> assertThat(redisTemplate.getExpire(key)).isBetween(1L, 30L));

        jdbc.sql("UPDATE products SET name = :name WHERE id = :id")
                .param("name", "캐시 확인")
                .param("id", productId)
                .update();
        assertThat(listOnSale())
                .singleElement()
                .satisfies(product -> assertThat(product.name()).isEqualTo("텀블러"));

        var update = client.patch()
                .uri("/api/v1/products/{productId}", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"name":"보온 텀블러","price":11000}
                        """)
                .exchange();
        assertThat(RestTestClientResponse.from(update)).hasStatusOk();
        assertThat(listOnSale())
                .singleElement()
                .satisfies(product -> assertThat(product.name()).isEqualTo("보온 텀블러"));

        var stop = client.post()
                .uri("/api/v1/products/{productId}/stop-sale", productId)
                .exchange();
        assertThat(RestTestClientResponse.from(stop)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(listOnSale()).isEmpty();

        var newProductId = registerProduct();
        assertThat(listOnSale()).extracting(ProductDetails::id).containsExactly(newProductId);

        redis.stop();
        assertThat(listOnSale()).extracting(ProductDetails::id).containsExactly(newProductId);
    }

    private List<ProductDetails> listOnSale() {
        var result = client.get()
                .uri("/api/v1/products?saleStatus=ON_SALE")
                .exchange()
                .returnResult(ListResponse.class);
        assertThat(RestTestClientResponse.from(result)).hasStatusOk();
        var response = result.getResponseBody();
        assertThat(response).isNotNull();
        return response.items();
    }

    private record ListResponse(List<ProductDetails> items) {}
}
