package com.example.member.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.member.bootstrap.api.testsupport.HttpIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

@DisplayName("회원 서비스 API 문서")
class ApiDocumentationIntegrationTest extends HttpIntegrationTest {
    @Test
    @DisplayName("Swagger UI가 Spring 코드에서 생성된 회원 가입 API 명세를 사용한다")
    void servesSwaggerUiWithGeneratedContract() {
        var ui = RestTestClientResponse.from(
                client.get().uri("/swagger-ui/index.html").exchange());
        assertThat(ui).hasStatusOk().hasContentTypeCompatibleWith(MediaType.TEXT_HTML);

        var config = RestTestClientResponse.from(
                client.get().uri("/v3/api-docs/swagger-config").exchange());
        assertThat(config).hasStatusOk().bodyJson().extractingPath("$.url").isEqualTo("/v3/api-docs");

        var spec = RestTestClientResponse.from(client.get().uri("/v3/api-docs").exchange());
        var document = assertThat(spec).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/members'].post";

        document.extractingPath(operation + ".tags[0]").isEqualTo("회원");
        document.extractingPath(operation + ".summary").isEqualTo("회원 가입");
        document.hasPath(operation + ".responses['201'].content['application/json'].schema");
        document.hasPath(operation + ".responses['400'].content['application/json'].schema");
        document.hasPath(operation + ".responses['409'].content['application/json'].schema");
        document.extractingPath("$.components.schemas.ApiResultRegisterMemberResponse.properties.data['$ref']")
                .isEqualTo("#/components/schemas/RegisterMemberResponse");
        document.doesNotHavePath("$.components.schemas.ApiResultRegisterMemberResponse.properties.error.type");
        document.hasPath("$.components.schemas.ErrorDetail.properties.code");
        var requestProperties = "$.components.schemas.RegisterMemberRequest.properties";
        document.extractingPath(requestProperties + ".name.maxLength").isEqualTo(255);
        document.extractingPath(requestProperties + ".phoneNumber.pattern")
                .asString()
                .matches(pattern -> java.util.regex.Pattern.compile(pattern)
                        .matcher("2-".repeat(254) + "2")
                        .matches())
                .matches(pattern -> !java.util.regex.Pattern.compile(pattern)
                        .matcher("2-".repeat(255) + "2")
                        .matches());
    }

    @Test
    @DisplayName("OpenAPI에 회원 조회 경로, 응답과 오류를 문서화한다")
    void documentsMemberLookup() {
        var spec = RestTestClientResponse.from(client.get().uri("/v3/api-docs").exchange());
        var document = assertThat(spec).hasStatusOk().bodyJson();
        var operation = "$.paths['/api/v1/members/{memberId}'].get";

        document.extractingPath(operation + ".operationId").isEqualTo("findMember");
        document.extractingPath(operation + ".parameters[0].name").isEqualTo("memberId");
        document.extractingPath(operation + ".parameters[0].schema.minimum").isEqualTo(1);
        document.hasPath(operation + ".responses['200'].content['application/json'].schema");
        document.hasPath(operation + ".responses['400'].content['application/json'].schema");
        document.hasPath(operation + ".responses['404'].content['application/json'].schema");
    }
}
