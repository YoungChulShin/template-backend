package com.example.member.application.domain.member;

import java.time.Instant;
import lombok.Getter;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;
import org.springframework.util.Assert;

@Getter
@Table("members")
public final class Member {
    @Id
    private final Long id;

    private final String name;
    private final PhoneNumber phoneNumber;
    private final Gender gender;
    private final Instant registeredAt;

    private Member(Long id, String name, PhoneNumber phoneNumber, Gender gender, Instant registeredAt) {
        Assert.isTrue(id == null || id > 0, "회원 ID는 0보다 커야 합니다.");
        Assert.hasText(name, "회원 이름은 필수입니다.");
        Assert.notNull(phoneNumber, "휴대폰 번호는 필수입니다.");
        Assert.notNull(gender, "성별은 필수입니다.");
        Assert.notNull(registeredAt, "가입일시는 필수입니다.");

        this.id = id;
        this.name = name;
        this.phoneNumber = phoneNumber;
        this.gender = gender;
        this.registeredAt = registeredAt;
    }

    public static Member register(RegisterMemberCommand command, Instant registeredAt) {
        Assert.notNull(command, "회원 등록 명령은 필수입니다.");

        return new Member(null, command.name(), command.phoneNumber(), command.gender(), registeredAt);
    }

    public static Member of(long id, String name, PhoneNumber phoneNumber, Gender gender, Instant registeredAt) {
        return new Member(id, name, phoneNumber, gender, registeredAt);
    }

    private Member withId(Long id) {
        return new Member(id, name, phoneNumber, gender, registeredAt);
    }
}
