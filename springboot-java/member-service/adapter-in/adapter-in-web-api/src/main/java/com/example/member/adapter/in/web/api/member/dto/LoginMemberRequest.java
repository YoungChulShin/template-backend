package com.example.member.adapter.in.web.api.member.dto;

import com.example.member.application.domain.member.PhoneNumber;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record LoginMemberRequest(
        @NotBlank(message = "휴대폰 번호는 필수입니다.")
        @Pattern(
                regexp = RegisterMemberRequest.PHONE_NUMBER_PATTERN,
                message = "휴대폰 번호는 하이픈을 제외하고 숫자 1~255자리로 입력해야 합니다.")
        @Schema(
                description = "가입한 휴대폰 번호. 하이픈은 있어도 되고 없어도 된다.",
                example = "010-1234-5678",
                pattern = RegisterMemberRequest.PHONE_NUMBER_PATTERN)
        String phoneNumber) {
    public PhoneNumber toPhoneNumber() {
        return new PhoneNumber(phoneNumber);
    }
}
