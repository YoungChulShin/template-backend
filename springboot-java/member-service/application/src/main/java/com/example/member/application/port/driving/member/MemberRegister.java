package com.example.member.application.port.driving.member;

import com.example.member.application.domain.member.Member;

/** 회원 등록 */
public interface MemberRegister {
    Member register(RegisterMemberCommand command);
}
