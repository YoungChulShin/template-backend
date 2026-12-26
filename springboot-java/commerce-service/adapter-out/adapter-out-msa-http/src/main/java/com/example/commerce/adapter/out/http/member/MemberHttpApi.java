package com.example.commerce.adapter.out.http.member;

import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.service.annotation.GetExchange;

interface MemberHttpApi {
    @ConcurrencyLimit(
            limitString = "${commerce.member-service.concurrency-limit}",
            policy = ConcurrencyLimit.ThrottlePolicy.REJECT)
    @Retryable(
            includes = {ResourceAccessException.class, HttpServerErrorException.class},
            maxRetries = 1,
            delay = 100)
    @GetExchange("/api/v1/members/{memberId}")
    MemberResult find(@PathVariable("memberId") long memberId);

    /** 회원 서비스의 공통 응답 중 성공한 결과. 실패는 HTTP 상태로 구분한다. */
    record MemberResult(MemberResponse data) {}

    /** 회원 서비스의 공통 응답 중 실패한 결과 */
    record MemberFailure(Error error) {
        record Error(String code) {}
    }

    record MemberResponse(long id, String phoneNumber) {}
}
