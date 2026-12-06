package com.example.member.adapter.driving.web.api.member.dto;

import com.example.member.application.domain.member.Member;
import io.swagger.v3.oas.annotations.media.Schema;

public record RegisterMemberResponse(
        @Schema(description = "생성된 회원 ID", minimum = "1", example = "42")
        long id) {
    public static RegisterMemberResponse from(Member member) {
        return new RegisterMemberResponse(member.getId());
    }
}
