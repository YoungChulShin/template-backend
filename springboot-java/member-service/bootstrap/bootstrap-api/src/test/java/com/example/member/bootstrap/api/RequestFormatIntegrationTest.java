package com.example.member.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.member.bootstrap.api.testsupport.HttpIntegrationTest;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

@DisplayName("요청 형식 HTTP 통합 테스트")
class RequestFormatIntegrationTest extends HttpIntegrationTest {
    private static final int MAX_BODY_BYTES = 1024 * 1024;

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcClient jdbc;

    @Test
    @DisplayName("JSON을 받지 않는 클라이언트의 요청은 처리하기 전에 406으로 거부하고 오류는 JSON으로 응답한다")
    void rejectsUnacceptableBeforeProcessing() throws Exception {
        var before = count();

        assertThat(post(BodyPublishers.ofString(body(0)), "application/xml")).isEqualTo(406);

        assertThat(count()).isEqualTo(before);
    }

    @Test
    @DisplayName("본문은 1MB까지 받고, 넘으면 크기를 미리 알리지 않아도 413으로 거부한다")
    void limitsBodySize() throws Exception {
        var largest = body(MAX_BODY_BYTES);
        var tooLarge = body(MAX_BODY_BYTES + 1);
        var before = count();

        assertThat(post(BodyPublishers.ofString(tooLarge), "*/*")).isEqualTo(413);
        assertThat(post(chunked(tooLarge), "*/*")).isEqualTo(413);
        assertThat(count()).isEqualTo(before);

        assertThat(post(chunked(largest), "*/*")).isEqualTo(201);
    }

    private int post(BodyPublisher body, String accept) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/members"))
                .header("Content-Type", "application/json")
                .header("Accept", accept)
                .POST(body)
                .build();
        try (var http = HttpClient.newHttpClient()) {
            var response = http.send(request, BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                assertThat(response.body()).contains("\"code\":\"INVALID_REQUEST\"");
            }

            return response.statusCode();
        }
    }

    /** 명세에 없는 필드로 본문을 정한 크기까지 채운다. */
    private static String body(int bytes) {
        var json = "{\"name\":\"kim\",\"phoneNumber\":\"01000000000\",\"gender\":\"MALE\",\"padding\":\"%s\"}";
        var length = json.formatted("").length();

        return json.formatted("a".repeat(Math.max(0, bytes - length)));
    }

    private static BodyPublisher chunked(String body) {
        return BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
    }

    private long count() {
        return jdbc.sql("SELECT COUNT(*) FROM members").query(Long.class).single();
    }
}
