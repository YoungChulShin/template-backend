package com.example.commerce.adapter.out.http.member;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;

interface MemberHttpApi {
    @GetExchange("/api/v1/members/{memberId}")
    MemberResponse find(@PathVariable("memberId") long memberId);

    record MemberResponse(long id, String phoneNumber) {}
}
