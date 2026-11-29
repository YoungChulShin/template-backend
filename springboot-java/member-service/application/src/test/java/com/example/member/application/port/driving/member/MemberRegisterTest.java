package com.example.member.application.port.driving.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.member.application.domain.member.DuplicatePhoneNumberException;
import com.example.member.application.domain.member.MemberFixture;
import com.example.member.application.port.driven.member.FakeMemberRepository;
import com.example.member.application.service.member.MemberRegisterService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("회원 등록 포트")
class MemberRegisterTest {
    @Test
    @DisplayName("가입 정보와 현재 시각으로 회원을 저장하고 저장소가 반환한 회원을 돌려준다")
    void registersMemberAndReturnsRepositoryResult() {
        var now = Instant.parse("2026-11-29T09:00:00Z");
        var clock = Clock.fixed(now, ZoneOffset.UTC);
        var command = MemberFixture.createRegisterMemberCommand();
        var savedMember = MemberFixture.createMember(command, now);
        var repository = new FakeMemberRepository(savedMember);
        MemberRegister memberRegister = new MemberRegisterService(repository, clock);

        var result = memberRegister.register(command);

        assertThat(repository.saveRequests()).singleElement().satisfies(member -> {
            assertThat(member.getName()).isEqualTo(command.name());
            assertThat(member.getPhoneNumber()).isEqualTo(command.phoneNumber());
            assertThat(member.getGender()).isEqualTo(command.gender());
            assertThat(member.getRegisteredAt()).isEqualTo(now);
        });
        assertThat(result).isSameAs(savedMember);
    }

    @Test
    @DisplayName("이미 가입된 휴대폰 번호로 다시 요청하면 저장 전에 거부한다")
    void rejectsDuplicateBeforeSaving() {
        var now = Instant.parse("2026-11-29T09:00:00Z");
        var command = MemberFixture.createRegisterMemberCommand();
        var repository = new FakeMemberRepository(MemberFixture.createMember(command, now));
        MemberRegister memberRegister = new MemberRegisterService(repository, Clock.fixed(now, ZoneOffset.UTC));
        memberRegister.register(command);

        assertThatExceptionOfType(DuplicatePhoneNumberException.class)
                .isThrownBy(() -> memberRegister.register(command));
        assertThat(repository.saveRequests()).hasSize(1);
    }
}
