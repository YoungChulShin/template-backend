package com.example.member.application.port.driven.member;

import com.example.member.application.domain.member.Member;

/** 회원 저장 */
public interface MemberRepository {
    Member save(Member member);
}
