package com.example.member.adapter.driving.web.api.member.dto;

import com.example.member.application.domain.member.Gender;
import com.example.member.application.domain.member.PhoneNumber;
import com.example.member.application.domain.member.RegisterMemberCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.hibernate.validator.constraints.CodePointLength;

public record RegisterMemberRequest(
        @NotBlank(message = "회원 이름은 필수입니다.")
        @CodePointLength(max = RegisterMemberRequest.MAX_LENGTH, message = "회원 이름은 255자 이하여야 합니다.")
        @Schema(
                description = "비어 있거나 공백으로만 이루어진 이름은 허용하지 않는다.",
                example = "김회원",
                maxLength = RegisterMemberRequest.MAX_LENGTH)
        String name,

        @NotBlank(message = "휴대폰 번호는 필수입니다.")
        @Pattern(
                regexp = RegisterMemberRequest.PHONE_NUMBER_PATTERN,
                message = "휴대폰 번호는 하이픈을 제외하고 숫자 1~255자리로 입력해야 합니다.")
        @Schema(
                description = "하이픈을 제외한 숫자는 1~255자리다. 하이픈을 제거한 번호로 중복을 판단한다.",
                example = "010-1234-5678",
                pattern = RegisterMemberRequest.PHONE_NUMBER_PATTERN)
        String phoneNumber,

        @NotBlank(message = "성별은 필수입니다.")
        @Pattern(regexp = "MALE|FEMALE", message = "성별은 MALE 또는 FEMALE이어야 합니다.")
        @Schema(
                allowableValues = {"MALE", "FEMALE"},
                example = "FEMALE")
        String gender) {
    private static final int MAX_LENGTH = 255;
    private static final String PHONE_NUMBER_PATTERN = "^-*(?:[0-9]-*){1," + MAX_LENGTH + "}(?![\\s\\S])";

    public RegisterMemberCommand toCommand() {
        return new RegisterMemberCommand(name, new PhoneNumber(phoneNumber), Gender.valueOf(gender));
    }
}
