package com.example.member.adapter.driving.web.api.member.dto;

import com.example.member.application.domain.member.Member;

public record RegisterMemberResponse(long id) {
    public static RegisterMemberResponse from(Member member) {
        return new RegisterMemberResponse(member.getId());
    }
}
