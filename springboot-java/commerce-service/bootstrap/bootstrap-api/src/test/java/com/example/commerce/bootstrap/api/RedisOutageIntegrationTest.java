package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.bootstrap.api.testsupport.ProductHttpIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Redis 장애 통합 테스트")
class RedisOutageIntegrationTest extends ProductHttpIntegrationTest {
    @Test
    @DisplayName("실행 중에 Redis가 멈춰도 상품을 조회하고 변경할 수 있고 전체 상태는 정상이며, 실패는 로그로 남긴다")
    void servesProductsWithoutRedis(CapturedOutput output) {
        var productId = registerProduct();
        readProduct(productId);
        redis.stop();

        assertThat(readProduct(productId).saleStatus()).isEqualTo("ON_SALE");
        var stopped = client.post()
                .uri("/api/v1/products/{productId}/stop-sale", productId)
                .exchange();
        assertThat(RestTestClientResponse.from(stopped)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(readProduct(productId).saleStatus()).isEqualTo("STOPPED");

        var health = client.get().uri("/actuator/health").exchange();
        assertThat(RestTestClientResponse.from(health)).hasStatusOk();
        assertThat(output).contains("캐시를 읽지 못해", "캐시에 저장하지 못했습니다.", "캐시를 지우지 못했습니다.");
    }
}
