package com.example.member.adapter.out.jdbc.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.member.adapter.out.jdbc.config.auditing.JdbcAuditingConfiguration;
import com.example.member.adapter.out.jdbc.support.conversion.JdbcConversionsConfiguration;
import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.MemberFixture;
import com.example.member.application.domain.member.RegisterMemberCommand;
import com.example.member.application.domain.member.exception.DuplicatePhoneNumberException;
import com.example.member.application.port.out.member.MemberRepository;
import com.example.member.testsupport.MySqlContainerTest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJdbcTest
@ContextConfiguration(
        classes = {JdbcAuditingConfiguration.class, JdbcConversionsConfiguration.class, MemberJdbcConfiguration.class})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@DisplayName("회원 저장 포트")
class MemberRepositoryTest extends MySqlContainerTest {
    @Autowired
    private MemberRepository repository;

    @Autowired
    private MemberJdbcRepository jdbcRepository;

    @Autowired
    private JdbcClient jdbcClient;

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

        var reloaded = jdbcRepository.findById(saved.getId()).orElseThrow();

        assertThat(reloaded).usingRecursiveComparison().isEqualTo(saved);
    }

    @Test
    @DisplayName("가입일시는 UTC 기준 마이크로초까지 DATETIME 컬럼에 저장된다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void storesRegisteredAtAsUtc() {
        var saved = repository.save(MemberFixture.createMember(Instant.parse("2026-11-29T09:00:00.123456789Z")));

        var stored = jdbcClient
                .sql("SELECT registered_at FROM members WHERE id = ?")
                .param(saved.getId())
                .query(LocalDateTime.class)
                .single();

        assertThat(stored).isEqualTo(LocalDateTime.of(2026, 11, 29, 9, 0, 0, 123_456_000));
        assertThat(saved.getRegisteredAt()).isEqualTo(Instant.parse("2026-11-29T09:00:00.123456Z"));
    }

    @Test
    @DisplayName("생성 시각과 수정 시각은 저장한 시각이며 UTC로 저장된다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void recordsCreatedAndUpdatedAt() {
        var before = Instant.now().truncatedTo(ChronoUnit.MICROS);
        var saved = repository.save(MemberFixture.createMember(Instant.parse("2026-11-29T09:00:00Z")));

        var stored = jdbcClient
                .sql("SELECT created_at FROM members WHERE id = ?")
                .param(saved.getId())
                .query(LocalDateTime.class)
                .single();

        assertThat(saved.getCreatedAt()).isBetween(before, Instant.now());
        assertThat(saved.getUpdatedAt()).isEqualTo(saved.getCreatedAt());
        assertThat(stored.toInstant(ZoneOffset.UTC)).isEqualTo(saved.getCreatedAt());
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
        var command = MemberFixture.createRegisterMemberCommand();
        var member = Member.register(command, Instant.parse("2026-11-29T09:00:00Z"));
        var duplicate = Member.register(command, Instant.parse("2026-11-29T09:00:00Z"));
        assertThat(repository.existsByPhoneNumber(member.getPhoneNumber())).isFalse();

        repository.save(member);

        assertThat(repository.existsByPhoneNumber(member.getPhoneNumber())).isTrue();
        assertThatExceptionOfType(DuplicatePhoneNumberException.class).isThrownBy(() -> repository.save(duplicate));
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
