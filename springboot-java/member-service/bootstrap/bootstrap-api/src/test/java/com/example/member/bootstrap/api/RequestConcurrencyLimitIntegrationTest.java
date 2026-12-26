package com.example.member.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.example.member.bootstrap.api.testsupport.HttpIntegrationTest;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@TestPropertySource(properties = "member.http.concurrency-limit=2")
@DisplayName("동시 처리 제한 HTTP 통합 테스트")
class RequestConcurrencyLimitIntegrationTest extends HttpIntegrationTest {
    private static final String API = "/api/v1/members/999999";

    @Autowired
    @Qualifier("readerDataSource")
    private HikariDataSource reader;

    @Test
    @DisplayName("동시 처리 수를 넘은 요청만 바로 503으로 거절하고, 처리가 끝나면 다시 받는다")
    void rejectsRequestsOverLimit() throws Exception {
        List<Connection> borrowed = new ArrayList<>();
        try (var clients = Executors.newVirtualThreadPerTaskExecutor()) {
            for (var i = 0; i < reader.getMaximumPoolSize(); i++) {
                borrowed.add(reader.getConnection());
            }
            try {
                var first = clients.submit(() -> get(API));
                var second = clients.submit(() -> get(API));
                await().untilAsserted(
                                () -> assertThat(reader.getHikariPoolMXBean().getThreadsAwaitingConnection())
                                        .isEqualTo(2));

                for (var i = 0; i < 3; i++) {
                    assertRejectedImmediately();
                }
                assertThat(get("/actuator/health/liveness")).hasStatus(HttpStatus.OK);

                close(borrowed);
                assertThat(first.get()).hasStatus(HttpStatus.NOT_FOUND);
                assertThat(second.get()).hasStatus(HttpStatus.NOT_FOUND);
            } finally {
                close(borrowed);
            }
        }

        for (var i = 0; i < 3; i++) {
            assertThat(get(API)).hasStatus(HttpStatus.NOT_FOUND);
        }
    }

    private void assertRejectedImmediately() {
        var startedAt = Instant.now();
        var response = get(API);

        assertThat(Duration.between(startedAt, Instant.now())).isLessThan(Duration.ofSeconds(1));
        assertThat(response)
                .hasStatus(HttpStatus.SERVICE_UNAVAILABLE)
                .containsHeader("Trace-Id")
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo("SERVICE_UNAVAILABLE");
    }

    private static void close(List<Connection> connections) throws Exception {
        for (var connection : connections) {
            connection.close();
        }
        connections.clear();
    }

    private RestTestClientResponse get(String uri) {
        return RestTestClientResponse.from(client.get().uri(uri).exchange());
    }
}
