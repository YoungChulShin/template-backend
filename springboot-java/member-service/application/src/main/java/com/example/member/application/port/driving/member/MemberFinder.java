package com.example.member.application.port.driving.member;

import com.example.member.application.domain.member.Member;

/** 회원 조회 */
public interface MemberFinder {
    Member find(long memberId);
}
