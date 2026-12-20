package com.example.commerce.application.port.out.member;

import java.util.Optional;

/** 주문 회원 정보 조회 */
public interface MemberClient {
    Optional<Member> find(long memberId);
}
