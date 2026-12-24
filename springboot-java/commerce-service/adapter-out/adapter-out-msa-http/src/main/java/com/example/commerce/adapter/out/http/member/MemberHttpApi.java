package com.example.commerce.adapter.out.http.member;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;

interface MemberHttpApi {
    @GetExchange("/api/v1/members/{memberId}")
    MemberResult find(@PathVariable("memberId") long memberId);

    /** 회원 서비스의 공통 응답 중 성공한 결과. 실패는 HTTP 상태로 구분한다. */
    record MemberResult(MemberResponse data) {}

    record MemberResponse(long id, String phoneNumber) {}
}
