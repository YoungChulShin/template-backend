package com.example.member.application.port.driven.member;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.member.application.domain.member.Gender;
import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;
import com.example.member.application.domain.member.RegisterMemberCommand;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@Testcontainers
@DisplayName("회원 저장 포트")
class MemberRepositoryTest {
    @Container
    static final MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class TestConfiguration {}

    @Test
    @DisplayName("회원 저장 후 발급된 ID와 가입 정보가 MySQL 행과 일치한다")
    void returnsPersistedMember() {
        var command = new RegisterMemberCommand("김민수", new PhoneNumber("010-1234-5678"), Gender.MALE);
        var registeredAt = Instant.parse("2026-11-29T09:00:00.123456Z");
        var member = Member.register(command, registeredAt);

        try (var context = new SpringApplicationBuilder(TestConfiguration.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=" + mysql.getJdbcUrl(),
                        "--spring.datasource.username=" + mysql.getUsername(),
                        "--spring.datasource.password=" + mysql.getPassword(),
                        "--spring.jpa.hibernate.ddl-auto=validate")) {
            var repository = context.getBean(MemberRepository.class);
            var saved = repository.save(member);

            assertThat(saved.getId()).isPositive();
            assertThat(saved.getName()).isEqualTo(command.name());
            assertThat(saved.getPhoneNumber()).isEqualTo(command.phoneNumber());
            assertThat(saved.getGender()).isEqualTo(command.gender());
            assertThat(saved.getRegisteredAt()).isEqualTo(registeredAt);

            var jdbc = context.getBean(JdbcClient.class);
            var row = jdbc.sql("SELECT name, phone_number, gender, registered_at FROM members WHERE id = ?")
                    .param(saved.getId())
                    .query((rs, index) -> new StoredMember(rs.getString("name"), rs.getString("phone_number"),
                            rs.getString("gender"), rs.getObject("registered_at", LocalDateTime.class)))
                    .single();

            assertThat(row).isEqualTo(new StoredMember(saved.getName(), saved.getPhoneNumber().value(),
                    saved.getGender().name(), LocalDateTime.ofInstant(saved.getRegisteredAt(), ZoneOffset.UTC)));
        }
    }

    private record StoredMember(String name, String phoneNumber, String gender, LocalDateTime registeredAt) {}
}
