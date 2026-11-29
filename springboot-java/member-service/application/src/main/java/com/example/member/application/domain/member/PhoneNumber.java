package com.example.member.application.domain.member;

import org.springframework.util.Assert;

public record PhoneNumber(String value) {
    public PhoneNumber {
        Assert.notNull(value, "휴대폰 번호는 필수입니다.");

        value = value.replace("-", "");
        if (!value.matches("[0-9]+")) {
            throw new IllegalArgumentException("휴대폰 번호는 하이픈을 제외하고 0부터 9까지의 숫자로만 입력해야 합니다.");
        }
    }
}
