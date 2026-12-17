package com.example.commerce.application.port.out.member;

import java.util.Optional;

/** 주문자 알림 수신 번호 조회 */
public interface OrderMemberFinder {
    Optional<String> findPhoneNumber(long memberId);
}
