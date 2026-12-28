package com.example.member.adapter.in.web.api.member;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.member.adapter.in.web.api.support.error.ApiExceptionHandler;
import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;
import com.example.member.application.port.in.member.MemberFinder;
import com.example.member.application.port.in.member.MemberRegister;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

@SpringJUnitWebConfig(MemberRegistrationControllerTest.WebConfig.class)
@DisplayName("회원 가입 API")
class MemberRegistrationControllerTest {
    @Autowired
    WebApplicationContext context;

    @Test
    @DisplayName("유효한 가입 요청에 201과 발급된 회원 ID를 반환한다")
    void returnsCreatedMemberId() {
        var response = MockMvcTester.from(context)
                .post()
                .uri("/api/v1/members")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"김회원","phoneNumber":"010-1234-5678","gender":"FEMALE"}
                        """)
                .exchange();

        assertThat(response).hasStatus(HttpStatus.CREATED).bodyJson().isStrictlyEqualTo("""
                        {"success":true,"data":{"id":42},"error":null}
                        """);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{",
                "{\"phoneNumber\":\"01012345678\",\"gender\":\"MALE\"}",
                "{\"name\":\"  \",\"phoneNumber\":\"01012345678\",\"gender\":\"MALE\"}",
                "{\"name\":\"김회원\",\"gender\":\"FEMALE\"}",
                "{\"name\":\"김회원\",\"phoneNumber\":\"---\",\"gender\":\"FEMALE\"}",
                "{\"name\":\"김회원\",\"phoneNumber\":\"０１０\",\"gender\":\"FEMALE\"}",
                "{\"name\":\"김회원\",\"phoneNumber\":\"01012345678\"}",
                "{\"name\":\"김회원\",\"phoneNumber\":\"01012345678\",\"gender\":\"male\"}",
                "{\"name\":\"김회원\",\"phoneNumber\":\"01012345678\",\"gender\":0}"
            })
    @DisplayName("가입 필수 값이 없거나 형식이 잘못되면 400과 INVALID_REQUEST 오류 코드를 반환한다")
    void rejectsInvalidRequest(String json) {
        var response = MockMvcTester.from(context)
                .post()
                .uri("/api/v1/members")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();

        assertThat(response)
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .bodyJson()
                .isStrictlyEqualTo("""
                        {"success":false,"data":null,"error":{"code":"INVALID_REQUEST","message":"요청 내용을 확인해 주세요."}}
                        """);
    }

    @Configuration
    @EnableWebMvc
    @Import({MemberController.class, ApiExceptionHandler.class})
    static class WebConfig {
        @Bean
        MemberRegister memberRegister() {
            return command -> Member.of(42L, command.name(), command.phoneNumber(), command.gender(), Instant.EPOCH);
        }

        @Bean
        MemberFinder memberFinder() {
            return new MemberFinder() {
                @Override
                public Member find(long memberId) {
                    throw new AssertionError("회원 가입 테스트에서 회원 조회 포트를 호출했습니다.");
                }

                @Override
                public Member find(PhoneNumber phoneNumber) {
                    throw new AssertionError("회원 가입 테스트에서 회원 조회 포트를 호출했습니다.");
                }
            };
        }
    }
}
