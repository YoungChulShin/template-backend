package com.example.member.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.member.bootstrap.api.testsupport.HttpIntegrationTest;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
    @DisplayName("회원 가입 후 발급된 ID로 조회하면 정규화된 번호와 가입 정보를 반환한다")
    void registersMember() {
        var result = register("010-1234-5678").returnResult(RegistrationResponse.class);

        assertThat(RestTestClientResponse.from(result))
                .hasStatus(HttpStatus.CREATED)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);

        var response = result.getResponseBody();
        assertThat(response).isNotNull();
        assertThat(response.id()).isPositive();

        assertMemberDetails(response.id(), "김회원", "01012345678");
    }

    @Test
    @DisplayName("성별이 null인 가입 요청은 400과 입력 오류 코드를 반환하고 회원을 저장하지 않는다")
    void rejectsInvalidRequestWithoutSavingMember() {
        var memberCountBefore = countMembers();

        var response = postRegistration("""
                {"name":"김회원","phoneNumber":"010-1357-2468","gender":null}
                """);

        assertInvalidRequest(response);
        assertThat(countMembers()).isEqualTo(memberCountBefore);
    }

    @ParameterizedTest(name = "{0} 길이 초과")
    @ValueSource(strings = {"name", "phoneNumber"})
    @DisplayName("이름 또는 정규화한 전화번호가 최대 길이를 넘으면 400을 반환하고 회원을 저장하지 않는다")
    void rejectsOverlongRegistrationInput(String field) {
        var memberCountBefore = countMembers();
        var name = field.equals("name") ? "가".repeat(256) : "김회원";
        var phoneNumber = field.equals("phoneNumber") ? "1-".repeat(255) + "1" : "010-1357-8642";

        assertInvalidRequest(register(name, phoneNumber));
        assertThat(countMembers()).isEqualTo(memberCountBefore);
    }

    @Test
    @DisplayName("최대 길이의 이름과 정규화된 번호로 가입한 뒤 같은 정보가 조회된다")
    void registersMemberWithMaximumLengthInput() {
        var name = "😀".repeat(255);
        var phoneNumber = "2".repeat(255);

        var result = register(name, "2-".repeat(254) + "2").returnResult(RegistrationResponse.class);
        assertThat(RestTestClientResponse.from(result)).hasStatus(HttpStatus.CREATED);

        var response = result.getResponseBody();
        assertThat(response).isNotNull();
        assertMemberDetails(response.id(), name, phoneNumber);
    }

    @Test
    @DisplayName("등록되지 않은 회원을 조회하면 404와 회원 없음 오류 코드를 반환한다")
    void rejectsMissingMember() {
        var response =
                client.get().uri("/api/v1/members/{memberId}", Long.MAX_VALUE).exchange();

        assertThat(RestTestClientResponse.from(response))
                .hasStatus(HttpStatus.NOT_FOUND)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("MEMBER_NOT_FOUND");
    }

    @Test
    @DisplayName("호출한 서비스가 보낸 trace ID를 이어받아 응답 헤더에 담는다")
    void continuesCallerTrace() {
        var traceId = "4bf92f3577b34da6a3ce929d0e0e4736";

        var response = client.get()
                .uri("/api/v1/members/{memberId}", Long.MAX_VALUE)
                .header("traceparent", "00-" + traceId + "-00f067aa0ba902b7-01")
                .exchange()
                .returnResult(String.class);

        assertThat(response.getResponseHeaders().getFirst("X-Trace-Id")).isEqualTo(traceId);
    }

    @ParameterizedTest(name = "잘못된 회원 ID {0}")
    @ValueSource(strings = {"0", "-1", "abc"})
    @DisplayName("회원 ID가 양의 정수가 아니면 400과 입력 오류 코드를 반환한다")
    void rejectsInvalidMemberId(String memberId) {
        var response = client.get().uri("/api/v1/members/{memberId}", memberId).exchange();

        assertInvalidRequest(response);
    }

    @Test
    @DisplayName("하이픈 표기만 다른 번호로 다시 가입하면 409와 중복 오류 코드를 반환한다")
    void rejectsDuplicatePhoneNumber() {
        var firstResponse = RestTestClientResponse.from(register("010-9876-5432"));
        assertThat(firstResponse).hasStatus(HttpStatus.CREATED);

        assertDuplicatePhoneNumber(RestTestClientResponse.from(register("01098765432")));
        assertOneMemberWithPhoneNumber("01098765432");
    }

    @Test
    @DisplayName("하이픈 표기만 다른 번호로 동시에 가입하면 한 요청만 성공하고 회원 한 명만 저장한다")
    void registersOnlyOneMemberWhenRequestsUseTheSamePhoneNumberConcurrently() throws Exception {
        var start = new CyclicBarrier(2);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var hyphenatedRequest = executor.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return register("010-2468-1357").returnResult(String.class);
            });
            var plainRequest = executor.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return register("01024681357").returnResult(String.class);
            });

            var responses =
                    List.of(hyphenatedRequest.get(10, TimeUnit.SECONDS), plainRequest.get(10, TimeUnit.SECONDS));

            assertThat(responses)
                    .extracting(response -> response.getStatus().value())
                    .containsExactlyInAnyOrder(201, 409);
            assertThat(responses)
                    .filteredOn(response -> response.getStatus().value() == 409)
                    .singleElement()
                    .satisfies(response -> assertDuplicatePhoneNumber(RestTestClientResponse.from(response)));
        }

        assertOneMemberWithPhoneNumber("01024681357");
    }

    private void assertMemberDetails(long memberId, String name, String phoneNumber) {
        var result = client.get()
                .uri("/api/v1/members/{memberId}", memberId)
                .exchange()
                .returnResult(MemberDetailsResponse.class);

        assertThat(RestTestClientResponse.from(result))
                .hasStatusOk()
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        var member = result.getResponseBody();
        assertThat(member).isNotNull();
        assertThat(member.id()).isEqualTo(memberId);
        assertThat(member.name()).isEqualTo(name);
        assertThat(member.phoneNumber()).isEqualTo(phoneNumber);
        assertThat(member.gender()).isEqualTo("FEMALE");
        assertThat(member.registeredAt()).isNotNull();
    }

    private void assertInvalidRequest(RestTestClient.ResponseSpec result) {
        assertThat(RestTestClientResponse.from(result))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("INVALID_REQUEST");
    }

    private void assertDuplicatePhoneNumber(RestTestClientResponse response) {
        assertThat(response)
                .hasStatus(HttpStatus.CONFLICT)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("DUPLICATE_PHONE_NUMBER");
    }

    private void assertOneMemberWithPhoneNumber(String phoneNumber) {
        var count = jdbc.sql("SELECT COUNT(*) FROM members WHERE phone_number = :phoneNumber")
                .param("phoneNumber", phoneNumber)
                .query(Long.class)
                .single();

        assertThat(count).isEqualTo(1L);
    }

    private long countMembers() {
        return jdbc.sql("SELECT COUNT(*) FROM members").query(Long.class).single();
    }

    private RestTestClient.ResponseSpec register(String phoneNumber) {
        return register("김회원", phoneNumber);
    }

    private RestTestClient.ResponseSpec register(String name, String phoneNumber) {
        return postRegistration("""
                {"name":"%s","phoneNumber":"%s","gender":"FEMALE"}
                """.formatted(name, phoneNumber));
    }

    private RestTestClient.ResponseSpec postRegistration(String requestBody) {
        return client.post()
                .uri("/api/v1/members")
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
                .exchange();
    }

    private record RegistrationResponse(long id) {}

    private record MemberDetailsResponse(
            long id, String name, String phoneNumber, String gender, Instant registeredAt) {}
}
