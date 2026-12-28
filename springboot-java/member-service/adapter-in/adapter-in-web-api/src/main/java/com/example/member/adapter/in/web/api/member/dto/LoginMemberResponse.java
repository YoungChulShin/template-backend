package com.example.member.adapter.in.web.api.member.dto;

import com.example.member.application.domain.member.Gender;
import com.example.member.application.domain.member.Member;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record LoginMemberResponse(
        @Schema(description = "회원 ID", minimum = "1", example = "42")
        long id,

        @Schema(description = "회원 이름", example = "김회원") String name,

        @Schema(description = "하이픈을 제거한 휴대폰 번호", example = "01012345678")
        String phoneNumber,

        @Schema(description = "회원 성별", example = "FEMALE") Gender gender,

        @Schema(description = "회원 가입 시각", example = "2026-12-06T09:00:00Z")
        Instant registeredAt) {
    public static LoginMemberResponse from(Member member) {
        return new LoginMemberResponse(
                member.getId(),
                member.getName(),
                member.getPhoneNumber().value(),
                member.getGender(),
                member.getRegisteredAt());
    }
}
