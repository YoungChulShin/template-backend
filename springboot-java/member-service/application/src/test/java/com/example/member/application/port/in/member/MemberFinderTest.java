package com.example.member.application.port.in.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.MemberFixture;
import com.example.member.application.domain.member.exception.MemberNotFoundException;
import com.example.member.application.port.out.member.FakeMemberRepository;
import com.example.member.application.service.member.MemberQueryService;
import com.example.member.application.support.error.ErrorCode;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("회원 조회 포트")
class MemberFinderTest {
    private static final long MEMBER_ID = 17L;

    private Member savedMember;
    private MemberFinder memberFinder;

    @BeforeEach
    void saveMember() {
        var command = MemberFixture.createRegisterMemberCommand();
        var registeredAt = Instant.parse("2026-11-29T09:00:00Z");
        savedMember = Member.of(MEMBER_ID, command.name(), command.phoneNumber(), command.gender(), registeredAt);
        var repository = new FakeMemberRepository(savedMember);
        repository.save(savedMember);
        memberFinder = new MemberQueryService(repository);
    }

    @Test
    @DisplayName("등록된 회원의 ID로 조회하면 저장소가 반환한 회원을 돌려준다")
    void findsMemberById() {
        assertThat(memberFinder.find(MEMBER_ID)).isSameAs(savedMember);
    }

    @Test
    @DisplayName("등록되지 않은 ID로 조회하면 회원을 찾을 수 없다는 오류를 반환한다")
    void rejectsMissingMember() {
        assertThatExceptionOfType(MemberNotFoundException.class)
                .isThrownBy(() -> memberFinder.find(MEMBER_ID + 1))
                .satisfies(exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.MEMBER_NOT_FOUND));
    }
}
