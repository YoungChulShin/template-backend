package com.example.member.adapter.driven.jpa.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.member.application.domain.member.DuplicatePhoneNumberException;
import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.MemberFixture;
import com.example.member.application.domain.member.RegisterMemberCommand;
import com.example.member.application.port.driven.member.MemberRepository;
import com.example.member.testsupport.MySqlContainerTest;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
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

    @Test
    @DisplayName("저장된 회원을 ID로 조회하면 가입 정보가 일치한다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void findsMemberById() {
        var member = MemberFixture.createMember(Instant.parse("2026-11-29T09:00:00.123456Z"));
        var saved = repository.save(member);

        var found = repository.findById(saved.getId());

        assertThat(found)
                .hasValueSatisfying(
                        actual -> assertThat(actual).usingRecursiveComparison().isEqualTo(saved));
    }

    @Test
    @DisplayName("저장된 회원이 없는 ID로 조회하면 빈 결과를 반환한다")
    void returnsEmptyForMissingMember() {
        assertThat(repository.findById(Long.MAX_VALUE)).isEmpty();
    }

    @Test
    @DisplayName("저장한 번호가 조회되고 같은 번호를 직접 저장해도 중복 가입 예외가 발생한다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void detectsRegisteredPhoneNumber() {
        var member = MemberFixture.createMember(Instant.parse("2026-11-29T09:00:00Z"));
        assertThat(repository.existsByPhoneNumber(member.getPhoneNumber())).isFalse();

        repository.save(member);

        assertThat(repository.existsByPhoneNumber(member.getPhoneNumber())).isTrue();
        assertThatExceptionOfType(DuplicatePhoneNumberException.class).isThrownBy(() -> repository.save(member));
    }

    @Test
    @DisplayName("휴대폰 번호 외의 저장 오류는 중복 가입 예외로 변환하지 않는다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void propagatesOtherIntegrityErrors() {
        var fixture = MemberFixture.createRegisterMemberCommand();
        var command = new RegisterMemberCommand("가".repeat(256), fixture.phoneNumber(), fixture.gender());
        var member = Member.register(command, Instant.parse("2026-11-29T09:00:00Z"));

        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> repository.save(member));
    }
}
