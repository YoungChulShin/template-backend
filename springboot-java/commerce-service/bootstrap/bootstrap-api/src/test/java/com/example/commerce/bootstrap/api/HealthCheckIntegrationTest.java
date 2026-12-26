package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.bootstrap.api.testsupport.HttpIntegrationTest;
import com.zaxxer.hikari.HikariDataSource;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@DisplayName("상태 확인 HTTP 통합 테스트")
class HealthCheckIntegrationTest extends HttpIntegrationTest {
    private static final String HEALTH = "/actuator/health";
    private static final String LIVENESS = "/actuator/health/liveness";
    private static final String READINESS = "/actuator/health/readiness";

    @Autowired
    private List<HikariDataSource> pools;

    @ParameterizedTest
    @ValueSource(strings = {HEALTH, LIVENESS, READINESS})
    @DisplayName("정상이면 200과 UP을 반환하고 상세 정보는 노출하지 않는다")
    void returnsUp(String uri) {
        assertHealth(uri, HttpStatus.OK, "UP");
        assertThat(get(uri)).bodyText().doesNotContain("components", "details");
    }

    @Test
    @DisplayName("DB에 연결할 수 없으면 전체 상태만 503이고, 생존과 준비 상태는 200을 유지해 요청을 계속 받는다")
    void keepsReceivingRequestsWithoutDatabase() {
        var docker = mysql.getDockerClient();
        docker.pauseContainerCmd(mysql.getContainerId()).exec();
        try {
            pools.forEach(pool -> pool.getHikariPoolMXBean().softEvictConnections());

            assertHealth(HEALTH, HttpStatus.SERVICE_UNAVAILABLE, "DOWN");
            assertHealth(LIVENESS, HttpStatus.OK, "UP");
            assertHealth(READINESS, HttpStatus.OK, "UP");
            assertThat(get("/api/v1/products/1"))
                    .hasStatus(HttpStatus.SERVICE_UNAVAILABLE)
                    .bodyJson()
                    .extractingPath("$.error.code")
                    .isEqualTo("SERVICE_UNAVAILABLE");
        } finally {
            docker.unpauseContainerCmd(mysql.getContainerId()).exec();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/env", "/actuator/configprops", "/actuator/beans", "/actuator/metrics"})
    @DisplayName("상태 확인 외의 운영 기능은 공개하지 않는다")
    void hidesOtherEndpoints(String uri) {
        assertThat(get(uri)).hasStatus(HttpStatus.NOT_FOUND);
    }

    private void assertHealth(String uri, HttpStatus status, String expected) {
        assertThat(get(uri))
                .hasStatus(status)
                .bodyJson()
                .extractingPath("$.status")
                .isEqualTo(expected);
    }

    private RestTestClientResponse get(String uri) {
        return RestTestClientResponse.from(client.get().uri(uri).exchange());
    }
}
