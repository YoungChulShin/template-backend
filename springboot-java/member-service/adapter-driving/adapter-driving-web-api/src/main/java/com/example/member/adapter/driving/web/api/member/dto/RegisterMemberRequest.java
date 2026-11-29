package com.example.member.adapter.driving.web.api.member.dto;

import com.example.member.application.domain.member.Gender;
import com.example.member.application.domain.member.PhoneNumber;
import com.example.member.application.domain.member.RegisterMemberCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record RegisterMemberRequest(
        @NotBlank(message = "회원 이름은 필수입니다.") String name,
        @NotBlank(message = "휴대폰 번호는 필수입니다.")
        @Pattern(regexp = "-*[0-9][0-9-]*", message = "휴대폰 번호는 하이픈을 제외하고 숫자로 입력해야 합니다.")
        String phoneNumber,
        @NotBlank(message = "성별은 필수입니다.")
        @Pattern(regexp = "MALE|FEMALE", message = "성별은 MALE 또는 FEMALE이어야 합니다.")
        String gender) {
    public RegisterMemberCommand toCommand() {
        return new RegisterMemberCommand(name, new PhoneNumber(phoneNumber), Gender.valueOf(gender));
    }
}
