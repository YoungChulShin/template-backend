package com.example.member.adapter.driven.jpa.member;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.member.application.domain.member.MemberFixture;
import com.example.member.application.port.driven.member.MemberRepository;
import com.example.member.testsupport.MySqlContainerTest;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@ContextConfiguration(classes = JpaAdapterConfiguration.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@DisplayName("회원 저장 포트")
class MemberRepositoryTest extends MySqlContainerTest {
    @Autowired
    private MemberRepository repository;

    @Autowired
    private MemberJpaRepository jpaRepository;

    @Test
    @DisplayName("회원 저장 후 발급된 ID와 가입 정보가 MySQL 행과 일치한다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void returnsPersistedMember() {
        var registeredAt = Instant.parse("2026-11-29T09:00:00.123456Z");
        var member = MemberFixture.createMember(registeredAt);

        var saved = repository.save(member);

        assertThat(saved.getId()).isPositive();
        assertThat(saved.getName()).isEqualTo(member.getName());
        assertThat(saved.getPhoneNumber()).isEqualTo(member.getPhoneNumber());
        assertThat(saved.getGender()).isEqualTo(member.getGender());
        assertThat(saved.getRegisteredAt()).isEqualTo(registeredAt);

        var reloaded = jpaRepository.findById(saved.getId()).orElseThrow().toDomain();

        assertThat(reloaded).usingRecursiveComparison().isEqualTo(saved);
    }
}
