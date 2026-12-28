package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.example.commerce.application.domain.product.UpdateProductCommand;
import com.example.commerce.application.domain.shared.Money;
import com.example.commerce.application.port.in.product.AdminProductManager;
import com.example.commerce.bootstrap.api.testsupport.OrderHttpIntegrationTest;
import java.math.BigDecimal;
import java.time.Duration;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@DisplayName("상품 상세 조회 캐시 통합 테스트")
class ProductCacheIntegrationTest extends OrderHttpIntegrationTest {
    @Autowired
    private StringRedisTemplate redis;

    @Autowired
    @Qualifier("writerDataSource")
    private DataSource writer;

    @Autowired
    private AdminProductManager productManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("한 번 조회한 상품은 1분 동안 캐시에서 같은 값으로 응답한다")
    void cachesProduct() {
        var productId = registerProduct();
        var first = readProduct(productId);
        JdbcClient.create(writer)
                .sql("UPDATE products SET name = '캐시를 거치지 않은 변경' WHERE id = ?")
                .param(productId)
                .update();

        assertThat(readProduct(productId)).isEqualTo(first);
        assertThat(redis.opsForValue().get(key(productId)))
                .isEqualTo(
                        "{\"id\":%d,\"name\":\"텀블러\",\"price\":12500.50,\"stockQuantity\":20,\"saleStatus\":\"ON_SALE\"}",
                        productId);
        assertThat(Duration.ofSeconds(redis.getExpire(key(productId))))
                .isBetween(Duration.ofSeconds(50), Duration.ofMinutes(1));
    }

    @Test
    @DisplayName("상품 정보나 판매 상태를 바꾸면 바로 바뀐 값으로 응답한다")
    void showsChangedProduct() {
        var productId = registerProduct();
        readProduct(productId);

        var updated = client.patch()
                .uri("/api/v1/admin/products/{productId}", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"name":"보온 텀블러","price":11000.50}
                        """)
                .exchange();
        assertThat(RestTestClientResponse.from(updated)).hasStatusOk();
        assertThat(readProduct(productId).name()).isEqualTo("보온 텀블러");

        changeSale(productId, "stop-sale");
        assertThat(readProduct(productId).saleStatus()).isEqualTo("STOPPED");
        changeSale(productId, "resume-sale");
        assertThat(readProduct(productId).saleStatus()).isEqualTo("ON_SALE");
    }

    @Test
    @DisplayName("주문을 취소해 재고가 바뀌면 바로 바뀐 재고로 응답한다")
    void showsRestoredStock() {
        var productId = registerProduct();
        var orderId = saveOrder(42L, productId);
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(20);

        var canceled = client.post()
                .uri("/api/v1/orders/{orderId}/cancel", orderId)
                .header("User-Id", "42")
                .exchange();

        assertThat(RestTestClientResponse.from(canceled)).hasStatus(HttpStatus.OK);
        assertThat(readProduct(productId).stockQuantity()).isEqualTo(23);
    }

    @Test
    @DisplayName("변경이 커밋된 뒤에 캐시를 지우고, 롤백되면 지우지 않는다")
    void evictsAfterCommit() {
        var productId = registerProduct();
        readProduct(productId);
        var transaction = new TransactionTemplate(transactionManager);
        var command = new UpdateProductCommand("보온 텀블러", Money.of(new BigDecimal("11000.50")));

        assertThatIllegalStateException()
                .isThrownBy(() -> transaction.executeWithoutResult(status -> {
                    productManager.updateInfo(productId, command);
                    throw new IllegalStateException("테스트 롤백");
                }));
        assertThat(redis.hasKey(key(productId))).isTrue();

        transaction.executeWithoutResult(status -> {
            productManager.updateInfo(productId, command);
            assertThat(redis.hasKey(key(productId))).isTrue();
        });
        assertThat(redis.hasKey(key(productId))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"JSON이 아닌 값", "{\"id\":1}"})
    @DisplayName("캐시의 값을 해석할 수 없으면 DB에서 읽고 캐시를 새로 저장한다")
    void ignoresUnreadableCache(String cached) {
        var productId = registerProduct();
        redis.opsForValue().set(key(productId), cached);

        assertThat(readProduct(productId).name()).isEqualTo("텀블러");
        assertThat(redis.opsForValue().get(key(productId))).contains("텀블러");
    }

    @Test
    @DisplayName("없는 상품은 캐시하지 않는다")
    void doesNotCacheMissingProduct() {
        var result = client.get().uri("/api/v1/products/{productId}", 999_999).exchange();

        assertThat(RestTestClientResponse.from(result)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(redis.hasKey(key(999_999))).isFalse();
    }

    private void changeSale(long productId, String action) {
        var result = client.post()
                .uri("/api/v1/admin/products/{productId}/" + action, productId)
                .exchange();
        assertThat(RestTestClientResponse.from(result)).hasStatus(HttpStatus.OK);
    }

    private static String key(long productId) {
        return "commerce:cache:productDetail:" + productId;
    }
}
