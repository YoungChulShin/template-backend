package com.example.member.adapter.driving.web.api.member.dto;

import com.example.member.application.domain.member.Gender;
import com.example.member.application.domain.member.PhoneNumber;
import com.example.member.application.domain.member.RegisterMemberCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record RegisterMemberRequest(
        @NotBlank(message = "회원 이름은 필수입니다.") @Schema(description = "비어 있거나 공백으로만 이루어진 이름은 허용하지 않는다.", example = "김회원")
        String name,

        @NotBlank(message = "휴대폰 번호는 필수입니다.")
        @Pattern(regexp = "-*[0-9][0-9-]*", message = "휴대폰 번호는 하이픈을 제외하고 숫자로 입력해야 합니다.")
        @Schema(
                description = "숫자가 하나 이상 필요하며, 하이픈을 제거한 번호로 중복을 판단한다.",
                example = "010-1234-5678",
                pattern = "^-*[0-9][0-9-]*(?![\\s\\S])")
        String phoneNumber,

        @NotBlank(message = "성별은 필수입니다.")
        @Pattern(regexp = "MALE|FEMALE", message = "성별은 MALE 또는 FEMALE이어야 합니다.")
        @Schema(
                allowableValues = {"MALE", "FEMALE"},
                example = "FEMALE")
        String gender) {
    public RegisterMemberCommand toCommand() {
        return new RegisterMemberCommand(name, new PhoneNumber(phoneNumber), Gender.valueOf(gender));
    }
}
