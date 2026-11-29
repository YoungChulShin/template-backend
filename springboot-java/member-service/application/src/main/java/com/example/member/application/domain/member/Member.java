package com.example.member.application.domain.member;

import java.time.Instant;
import org.springframework.util.Assert;

public record Member(String name, PhoneNumber phoneNumber, Gender gender, Instant registeredAt) {
    public Member {
        Assert.hasText(name, "회원 이름은 필수입니다.");
    }
}
