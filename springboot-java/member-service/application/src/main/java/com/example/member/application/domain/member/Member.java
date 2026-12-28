package com.example.member.application.domain.member;

import com.example.member.application.domain.BaseEntity;
import java.time.Instant;
import lombok.Getter;
import org.springframework.data.relational.core.mapping.Table;
import org.springframework.util.Assert;

@Getter
@Table("members")
public final class Member extends BaseEntity {
    private final String name;
    private final PhoneNumber phoneNumber;
    private final Gender gender;
    private final Instant registeredAt;

    private Member(Long id, String name, PhoneNumber phoneNumber, Gender gender, Instant registeredAt) {
        super(id);
        Assert.hasText(name, "회원 이름은 필수입니다.");
        Assert.notNull(phoneNumber, "휴대폰 번호는 필수입니다.");
        Assert.notNull(gender, "성별은 필수입니다.");
        Assert.notNull(registeredAt, "가입일시는 필수입니다.");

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
}
