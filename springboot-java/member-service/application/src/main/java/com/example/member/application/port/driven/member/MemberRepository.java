package com.example.member.application.port.driven.member;

import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;

/** 회원 저장 */
public interface MemberRepository {
    boolean existsByPhoneNumber(PhoneNumber phoneNumber);

    Member save(Member member);
}
