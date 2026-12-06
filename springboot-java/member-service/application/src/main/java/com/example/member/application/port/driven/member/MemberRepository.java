package com.example.member.application.port.driven.member;

import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;
import java.util.Optional;

/** 회원 저장 및 조회 */
public interface MemberRepository {
    Optional<Member> findById(long id);

    boolean existsByPhoneNumber(PhoneNumber phoneNumber);

    Member save(Member member);
}
