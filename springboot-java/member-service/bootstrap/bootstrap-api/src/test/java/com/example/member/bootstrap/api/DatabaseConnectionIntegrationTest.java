package com.example.member.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.member.bootstrap.api.testsupport.HttpIntegrationTest;
import java.sql.Connection;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@TestPropertySource(
        properties = {
            "spring.datasource.reader.hikari.data-source-properties.socketTimeout=2000",
            "spring.jdbc.template.query-timeout=1s",
            "spring.transaction.default-timeout=1s"
        })
@DisplayName("DB 연결 통합 테스트")
class DatabaseConnectionIntegrationTest extends HttpIntegrationTest {
    @Autowired
    @Qualifier("writerDataSource")
    private DataSource writer;

    @Autowired
    @Qualifier("readerDataSource")
    private DataSource reader;

    @Autowired
    private JdbcClient jdbc;

    @Value("${spring.datasource.reader.hikari.maximum-pool-size}")
    private int maximumPoolSize;

    @Test
    @DisplayName("커넥션 풀이 가득 차면 3초만 기다린 뒤 503을 반환하고, 연결이 돌아오면 다시 처리한다")
    void rejectsWhenPoolIsExhausted() throws Exception {
        List<Connection> borrowed = new ArrayList<>();
        try {
            for (var i = 0; i < maximumPoolSize; i++) {
                borrowed.add(reader.getConnection());
            }

            assertUnavailable();
        } finally {
            for (var connection : borrowed) {
                connection.close();
            }
        }

        assertThat(request()).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("DB가 응답 없이 멈추면 503을 반환하고, DB가 돌아오면 다시 처리한다")
    void rejectsWhileDatabaseIsFrozen() {
        assertThat(request()).hasStatus(HttpStatus.NOT_FOUND);
        var docker = mysql.getDockerClient();

        docker.pauseContainerCmd(mysql.getContainerId()).exec();
        try {
            assertUnavailable();
        } finally {
            docker.unpauseContainerCmd(mysql.getContainerId()).exec();
        }

        assertThat(request()).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("트랜잭션이 제한 시간을 넘기면 쿼리를 멈추고 503을 반환한다")
    void cutsSlowTransaction() throws Exception {
        try (var connection = writer.getConnection();
                var statement = connection.createStatement()) {
            statement.execute("LOCK TABLES members WRITE");
            try {
                assertUnavailable();
            } finally {
                statement.execute("UNLOCK TABLES");
            }
        }

        assertThat(request()).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("트랜잭션 밖의 쿼리도 제한 시간을 넘기면 멈춘다")
    void cutsSlowQueryOutsideTransaction() {
        assertThatExceptionOfType(QueryTimeoutException.class)
                .isThrownBy(
                        () -> jdbc.sql("SELECT SLEEP(5)").query(Integer.class).single());
    }

    private void assertUnavailable() {
        var startedAt = Instant.now();

        assertThat(request())
                .hasStatus(HttpStatus.SERVICE_UNAVAILABLE)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo("SERVICE_UNAVAILABLE");
        assertThat(Duration.between(startedAt, Instant.now())).isLessThan(Duration.ofSeconds(6));
    }

    private RestTestClientResponse request() {
        return RestTestClientResponse.from(
                client.get().uri("/api/v1/members/999999").exchange());
    }
}
