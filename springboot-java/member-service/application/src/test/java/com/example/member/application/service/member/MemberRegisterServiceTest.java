package com.example.member.application.service.member;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.member.application.domain.member.Gender;
import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;
import com.example.member.application.domain.member.RegisterMemberCommand;
import com.example.member.application.port.driven.member.MemberRepository;
import com.example.member.application.port.driving.member.MemberRegister;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("회원 가입 서비스")
class MemberRegisterServiceTest {
    @Test
    @DisplayName("가입 정보와 현재 시각으로 회원을 저장하고 저장소가 반환한 회원을 돌려준다")
    void registersMemberAndReturnsRepositoryResult() {
        var now = Instant.parse("2026-11-29T09:00:00Z");
        var clock = Clock.fixed(now, ZoneOffset.UTC);
        var phoneNumber = new PhoneNumber("010-1234-5678");
        var command = new RegisterMemberCommand("김민수", phoneNumber, Gender.MALE);
        var savedMember = Member.register(command, now);
        var saveRequests = new ArrayList<Member>();
        MemberRepository repository = member -> {
            saveRequests.add(member);
            return savedMember;
        };
        MemberRegister service = new MemberRegisterService(repository, clock);

        var result = service.register(command);

        assertThat(saveRequests).singleElement().satisfies(member -> {
            assertThat(member.getName()).isEqualTo("김민수");
            assertThat(member.getPhoneNumber()).isEqualTo(phoneNumber);
            assertThat(member.getGender()).isEqualTo(Gender.MALE);
            assertThat(member.getRegisteredAt()).isEqualTo(now);
        });
        assertThat(result).isSameAs(savedMember);
    }
}
