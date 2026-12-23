package com.example.member.application.port.in.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.member.application.domain.member.MemberFixture;
import com.example.member.application.domain.member.exception.DuplicatePhoneNumberException;
import com.example.member.application.port.out.member.FakeMemberRepository;
import com.example.member.application.service.member.MemberModifyService;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("회원 등록 포트")
class MemberRegisterTest {
    @Test
    @DisplayName("가입 정보와 현재 시각으로 회원을 저장하고 저장소가 반환한 회원을 돌려준다")
    void registersMemberAndReturnsRepositoryResult() {
        var command = MemberFixture.createRegisterMemberCommand();
        var savedMember = MemberFixture.createMember(command, Instant.parse("2026-11-29T09:00:00Z"));
        var repository = new FakeMemberRepository(savedMember);
        MemberRegister memberRegister = new MemberModifyService(repository);

        var before = Instant.now();
        var result = memberRegister.register(command);
        var after = Instant.now();

        assertThat(repository.saveRequests()).singleElement().satisfies(member -> {
            assertThat(member.getName()).isEqualTo(command.name());
            assertThat(member.getPhoneNumber()).isEqualTo(command.phoneNumber());
            assertThat(member.getGender()).isEqualTo(command.gender());
            assertThat(member.getRegisteredAt()).isBetween(before, after);
        });
        assertThat(result).isSameAs(savedMember);
    }

    @Test
    @DisplayName("이미 가입된 휴대폰 번호로 다시 요청하면 저장 전에 거부한다")
    void rejectsDuplicateBeforeSaving() {
        var now = Instant.parse("2026-11-29T09:00:00Z");
        var command = MemberFixture.createRegisterMemberCommand();
        var repository = new FakeMemberRepository(MemberFixture.createMember(command, now));
        MemberRegister memberRegister = new MemberModifyService(repository);
        memberRegister.register(command);

        assertThatExceptionOfType(DuplicatePhoneNumberException.class)
                .isThrownBy(() -> memberRegister.register(command));
        assertThat(repository.saveRequests()).hasSize(1);
    }
}
