package com.example.member.application.domain.member;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("회원")
class MemberTest {
    @Test
    @DisplayName("가입한 회원은 이름, 휴대폰 번호, 성별과 가입일시를 보관한다")
    void createsMemberWithRegistrationDetails() {
        var phoneNumber = new PhoneNumber("010-1234-5678");
        var registeredAt = Instant.parse("2026-11-29T09:00:00Z");

        var member = new Member("김민수", phoneNumber, Gender.MALE, registeredAt);

        assertEquals("김민수", member.name());
        assertEquals(phoneNumber, member.phoneNumber());
        assertEquals(Gender.MALE, member.gender());
        assertEquals(registeredAt, member.registeredAt());
    }
}
