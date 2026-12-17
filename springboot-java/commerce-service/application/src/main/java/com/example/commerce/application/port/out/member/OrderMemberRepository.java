package com.example.commerce.application.port.out.member;

import java.util.Optional;

/** 주문 회원 정보 조회 */
public interface OrderMemberRepository {
    Optional<String> findPhoneNumber(long memberId);
}
