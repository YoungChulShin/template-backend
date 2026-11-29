package com.example.member.application.port.driven.member;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.member.adapter.driven.jpa.member.JpaAdapterConfiguration;
import com.example.member.application.domain.member.MemberFixture;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@ContextConfiguration(classes = JpaAdapterConfiguration.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@DisplayName("회원 저장 포트")
class MemberRepositoryTest {
    @Container
    static final MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @DynamicPropertySource
    static void configureMySql(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", mysql::getJdbcUrl);
        properties.add("spring.datasource.username", mysql::getUsername);
        properties.add("spring.datasource.password", mysql::getPassword);
    }

    @Test
    @DisplayName("회원 저장 후 발급된 ID와 가입 정보가 MySQL 행과 일치한다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void returnsPersistedMember(@Autowired MemberRepository repository, @Autowired JdbcClient jdbc) {
        var registeredAt = Instant.parse("2026-11-29T09:00:00.123456Z");
        var member = MemberFixture.createMember(registeredAt);

        var saved = repository.save(member);

        assertThat(saved.getId()).isPositive();
        assertThat(saved.getName()).isEqualTo(member.getName());
        assertThat(saved.getPhoneNumber()).isEqualTo(member.getPhoneNumber());
        assertThat(saved.getGender()).isEqualTo(member.getGender());
        assertThat(saved.getRegisteredAt()).isEqualTo(registeredAt);

        var row = jdbc.sql("SELECT name, phone_number, gender, registered_at FROM members WHERE id = ?")
                .param(saved.getId())
                .query((rs, index) -> new StoredMember(rs.getString("name"), rs.getString("phone_number"),
                        rs.getString("gender"), rs.getObject("registered_at", LocalDateTime.class)))
                .single();

        assertThat(row).isEqualTo(new StoredMember(saved.getName(), saved.getPhoneNumber().value(),
                saved.getGender().name(), LocalDateTime.ofInstant(saved.getRegisteredAt(), ZoneOffset.UTC)));
    }

    private record StoredMember(String name, String phoneNumber, String gender, LocalDateTime registeredAt) {}
}
