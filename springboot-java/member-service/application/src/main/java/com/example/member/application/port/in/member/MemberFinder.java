package com.example.member.application.port.in.member;

import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;

/** 회원 조회 */
public interface MemberFinder {
    Member find(long memberId);

    /** 휴대폰 번호로 로그인할 때 쓴다. 본인인지는 확인하지 않는다. */
    Member find(PhoneNumber phoneNumber);
}
