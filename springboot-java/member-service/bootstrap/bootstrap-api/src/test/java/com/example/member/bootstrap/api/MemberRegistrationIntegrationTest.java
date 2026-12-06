package com.example.member.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.member.bootstrap.api.testsupport.HttpIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@DisplayName("회원 가입 HTTP 통합 테스트")
class MemberRegistrationIntegrationTest extends HttpIntegrationTest {
    @Autowired
    private JdbcClient jdbc;

    @Test
    @DisplayName("회원 가입은 201과 ID를 반환하고 정규화된 번호를 MySQL에 저장한다")
    void registersMember() {
        var result = register("010-1234-5678").returnResult(RegistrationResponse.class);

        assertThat(RestTestClientResponse.from(result))
                .hasStatus(HttpStatus.CREATED)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);

        var response = result.getResponseBody();
        assertThat(response).isNotNull();
        assertThat(response.id()).isPositive();

        var stored = jdbc.sql("SELECT name, phone_number, gender FROM members WHERE id = :id")
                .param("id", response.id())
                .query(StoredMember.class)
                .single();

        assertThat(stored).isEqualTo(new StoredMember("김회원", "01012345678", "FEMALE"));
    }

    @Test
    @DisplayName("하이픈 표기만 다른 번호로 다시 가입하면 409와 중복 오류 코드를 반환한다")
    void rejectsDuplicatePhoneNumber() {
        var firstResponse = RestTestClientResponse.from(register("010-9876-5432"));
        assertThat(firstResponse).hasStatus(HttpStatus.CREATED);

        var duplicateResponse = RestTestClientResponse.from(register("01098765432"));
        assertThat(duplicateResponse)
                .hasStatus(HttpStatus.CONFLICT)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("DUPLICATE_PHONE_NUMBER");

        var count = jdbc.sql("SELECT COUNT(*) FROM members WHERE phone_number = :phoneNumber")
                .param("phoneNumber", "01098765432")
                .query(Long.class)
                .single();

        assertThat(count).isEqualTo(1L);
    }

    private RestTestClient.ResponseSpec register(String phoneNumber) {
        return client.post()
                .uri("/api/v1/members")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"name":"김회원","phoneNumber":"%s","gender":"FEMALE"}
                        """.formatted(phoneNumber))
                .exchange();
    }

    private record RegistrationResponse(long id) {}

    private record StoredMember(String name, String phoneNumber, String gender) {}
}
