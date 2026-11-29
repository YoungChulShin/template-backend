package com.example.member.adapter.driving.web.api.external.member;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.member.application.domain.member.Member;
import com.example.member.application.port.driving.member.MemberRegister;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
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
        var response = MockMvcTester.from(context).post().uri("/members")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"김회원","phoneNumber":"010-1234-5678","gender":"FEMALE"}
                        """)
                .exchange();

        assertThat(response).hasStatus(HttpStatus.CREATED)
                .bodyJson().isStrictlyEqualTo("""
                        {"id":42}
                        """);
    }

    @Configuration
    @EnableWebMvc
    @ComponentScan(basePackageClasses = MemberRegistrationControllerTest.class)
    static class WebConfig {
        @Bean
        MemberRegister memberRegister() {
            return command -> Member.of(42L, command.name(), command.phoneNumber(), command.gender(), Instant.EPOCH);
        }
    }
}
