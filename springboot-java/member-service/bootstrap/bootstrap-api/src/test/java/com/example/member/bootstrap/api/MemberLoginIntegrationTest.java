package com.example.member.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.member.bootstrap.api.testsupport.HttpIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@ExtendWith(OutputCaptureExtension.class)
@DisplayName("회원 로그인 HTTP 통합 테스트")
class MemberLoginIntegrationTest extends HttpIntegrationTest {
    @ParameterizedTest
    @ValueSource(strings = {"010-7777-1234", "01077775678"})
    @DisplayName("가입한 휴대폰 번호면 하이픈과 관계없이 회원을 반환하고 번호를 로그에 남기지 않는다")
    void logsInWithPhoneNumber(String phoneNumber, CapturedOutput output) {
        var normalized = phoneNumber.replace("-", "");
        var registered = post(
                "/api/v1/members",
                "{\"name\":\"김로그인\",\"phoneNumber\":\"%s\",\"gender\":\"FEMALE\"}".formatted(normalized));
        assertThat(RestTestClientResponse.from(registered)).hasStatus(HttpStatus.CREATED);

        var body = assertThat(RestTestClientResponse.from(login(phoneNumber)))
                .hasStatusOk()
                .bodyJson();

        body.extractingPath("$.data.name").isEqualTo("김로그인");
        body.extractingPath("$.data.phoneNumber").isEqualTo(normalized);
        assertThat(output).contains("/api/v1/members/login").doesNotContain(phoneNumber, normalized);
    }

    @Test
    @DisplayName("가입하지 않은 번호면 404와 회원 없음 코드를 반환한다")
    void rejectsUnknownPhoneNumber() {
        assertError(login("010-0000-9999"), HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "전화번호", "---"})
    @DisplayName("휴대폰 번호 형식이 다르면 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidPhoneNumber(String phoneNumber) {
        assertError(login(phoneNumber), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1077771234", "-1234", "1.5", "true", "null"})
    @DisplayName("휴대폰 번호가 문자열이 아니면 문자열로 바꾸지 않고 400을 반환한다")
    void rejectsNonStringPhoneNumber(String json) {
        assertError(
                post("/api/v1/members/login", "{\"phoneNumber\":%s}".formatted(json)),
                HttpStatus.BAD_REQUEST,
                "INVALID_REQUEST");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"phoneNumber\":\"01000000001\",\"phoneNumber\":\"01000000002\"}",
                "{\"phoneNumber\":\"01000000001\",\"unknown\":{\"a\":1,\"a\":2}}"
            })
    @DisplayName("한 객체에 같은 이름이 두 번 나오면 400을 반환한다")
    void rejectsDuplicateNames(String body) {
        assertError(post("/api/v1/members/login", body), HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    private RestTestClient.ResponseSpec login(String phoneNumber) {
        return post("/api/v1/members/login", "{\"phoneNumber\":\"%s\"}".formatted(phoneNumber));
    }

    private RestTestClient.ResponseSpec post(String uri, String body) {
        return client.post()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange();
    }

    private static void assertError(RestTestClient.ResponseSpec result, HttpStatus status, String code) {
        assertThat(RestTestClientResponse.from(result))
                .hasStatus(status)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo(code);
    }
}
