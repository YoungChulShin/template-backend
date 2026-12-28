package com.example.member.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.example.member.bootstrap.api.testsupport.HttpIntegrationTest;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
@DisplayName("회원 가입 HTTP 통합 테스트")
class MemberRegistrationIntegrationTest extends HttpIntegrationTest {
    @Autowired
    private JdbcClient jdbc;

    @Test
    @DisplayName("회원 가입 후 발급된 ID로 조회하면 정규화된 번호와 가입 정보를 반환한다")
    void registersMember() {
        var result = register("010-1234-5678").returnResult(bodyOf(RegistrationResponse.class));

        assertThat(RestTestClientResponse.from(result))
                .hasStatus(HttpStatus.CREATED)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);

        var response = result.getResponseBody().data();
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

        var result = register(name, "2-".repeat(254) + "2").returnResult(bodyOf(RegistrationResponse.class));
        assertThat(RestTestClientResponse.from(result)).hasStatus(HttpStatus.CREATED);

        var response = result.getResponseBody().data();
        assertThat(response).isNotNull();
        assertMemberDetails(response.id(), name, phoneNumber);
    }

    @Test
    @DisplayName("휴대폰 번호를 숫자로 보내면 400을 반환하고 회원을 저장하지 않는다")
    void rejectsNumericPhoneNumber() {
        var memberCountBefore = countMembers();

        assertInvalidRequest(client.post()
                .uri("/api/v1/members")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"김회원\",\"phoneNumber\":1012345678,\"gender\":\"FEMALE\"}")
                .exchange());
        assertThat(countMembers()).isEqualTo(memberCountBefore);
    }

    @Test
    @DisplayName("등록되지 않은 회원을 조회하면 404와 회원 없음 오류 코드를 반환한다")
    void rejectsMissingMember() {
        var response =
                client.get().uri("/api/v1/members/{memberId}", Long.MAX_VALUE).exchange();

        assertThat(RestTestClientResponse.from(response))
                .hasStatus(HttpStatus.NOT_FOUND)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo("MEMBER_NOT_FOUND");
    }

    @Test
    @DisplayName("요청과 응답 본문을 로그에 남기되 이름과 휴대폰 번호는 가리고, 클라이언트에는 원래 값을 반환한다")
    void masksPersonalDataInLogs(CapturedOutput output) {
        var id = register("로그확인", "010-2222-3333")
                .returnResult(bodyOf(RegistrationResponse.class))
                .getResponseBody()
                .data()
                .id();

        assertMemberDetails(id, "로그확인", "01022223333");

        await().untilAsserted(() -> {
            assertThat(logs(output, "/api/v1/members", false))
                    .singleElement()
                    .satisfies(log -> assertThat(log.path("request_body").asString())
                            .isEqualTo("{\"name\":\"***\",\"phoneNumber\":\"***\",\"gender\":\"FEMALE\"}"));
            assertThat(logs(output, "/api/v1/members/" + id, true))
                    .singleElement()
                    .satisfies(log -> assertThat(log.path("response_body").asString())
                            .contains("\"id\":" + id, "\"name\":\"***\"", "\"phoneNumber\":\"***\""));
        });
        assertThat(output).doesNotContain("2222-3333", "22223333", "로그확인");
    }

    @Test
    @DisplayName("해석할 수 없는 요청 본문은 원문을 로그에 남기지 않는다")
    void doesNotLogMalformedBody(CapturedOutput output) {
        assertInvalidRequest(postRegistration("{\"name\":\"로그확인\",\"phoneNumber\":\"010-2222-3333\""));

        await().untilAsserted(() -> assertThat(logs(output, "/api/v1/members", false))
                .singleElement()
                .satisfies(
                        log -> assertThat(log.path("request_body").asString()).startsWith("(해석할 수 없는 JSON")));
        assertThat(output).doesNotContain("2222-3333", "로그확인");
    }

    @Test
    @DisplayName("로그에 남길 수 없을 만큼 긴 요청 본문도 그대로 처리한다")
    void processesRequestBodyTooLongToLog(CapturedOutput output) {
        var request = " ".repeat(20_000) + """
                {"name":"김회원","phoneNumber":"010-3333-4444","gender":"FEMALE"}
                """;

        assertThat(RestTestClientResponse.from(postRegistration(request))).hasStatus(HttpStatus.CREATED);

        await().untilAsserted(() -> assertThat(logs(output, "/api/v1/members", false))
                .singleElement()
                .satisfies(
                        log -> assertThat(log.path("request_body").asString()).isEqualTo("(10240바이트를 넘는 본문)")));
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

        assertThat(response.getResponseHeaders().getFirst("Trace-Id")).isEqualTo(traceId);
    }

    @Test
    @DisplayName("컨트롤러에 도달하지 못한 요청의 오류도 오류 코드와 함께 같은 형식으로 반환한다")
    void returnsProblemForRequestsRejectedBeforeController() {
        assertProblem(client.get().uri("/api/v1/unknown").exchange(), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");

        var notAllowed = client.delete().uri("/api/v1/members").exchange();
        assertProblem(notAllowed, HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED");
        assertThat(notAllowed.returnResult(String.class).getResponseHeaders().getAllow())
                .containsExactly(HttpMethod.POST);

        var unsupported = client.post()
                .uri("/api/v1/members")
                .contentType(MediaType.TEXT_PLAIN)
                .body("회원")
                .exchange();
        assertProblem(unsupported, HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE");

        var memberId = register("010-1111-9999")
                .returnResult(bodyOf(RegistrationResponse.class))
                .getResponseBody()
                .data()
                .id();
        var notAcceptable = client.get()
                .uri("/api/v1/members/{memberId}", memberId)
                .accept(MediaType.APPLICATION_XML)
                .exchange();
        assertProblem(notAcceptable, HttpStatus.NOT_ACCEPTABLE, "INVALID_REQUEST");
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
                .returnResult(bodyOf(MemberDetailsResponse.class));

        assertThat(RestTestClientResponse.from(result))
                .hasStatusOk()
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        var member = result.getResponseBody().data();
        assertThat(member).isNotNull();
        assertThat(member.id()).isEqualTo(memberId);
        assertThat(member.name()).isEqualTo(name);
        assertThat(member.phoneNumber()).isEqualTo(phoneNumber);
        assertThat(member.gender()).isEqualTo("FEMALE");
        assertThat(member.registeredAt()).isNotNull();
    }

    private void assertProblem(RestTestClient.ResponseSpec result, HttpStatus status, String code) {
        assertThat(RestTestClientResponse.from(result))
                .hasStatus(status)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo(code);
    }

    private void assertInvalidRequest(RestTestClient.ResponseSpec result) {
        assertThat(RestTestClientResponse.from(result))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .bodyJson()
                .extractingPath("$.error.code")
                .isEqualTo("INVALID_REQUEST");
    }

    private void assertDuplicatePhoneNumber(RestTestClientResponse response) {
        assertThat(response)
                .hasStatus(HttpStatus.CONFLICT)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .bodyJson()
                .extractingPath("$.error.code")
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

    /** JSON으로 출력된 로그 중 해당 요청의 요청 로그 또는 응답 로그를 찾는다. */
    private static List<JsonNode> logs(CapturedOutput output, String uri, boolean response) {
        return output.getOut()
                .lines()
                .filter(line -> line.startsWith("{"))
                .map(JsonMapper.shared()::readTree)
                .filter(log -> log.path("url_path").asString("").equals(uri) && log.has("http_status") == response)
                .toList();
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
