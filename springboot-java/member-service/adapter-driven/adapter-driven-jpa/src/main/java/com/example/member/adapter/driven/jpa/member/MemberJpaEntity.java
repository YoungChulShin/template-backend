package com.example.member.adapter.driven.jpa.member;

import com.example.member.application.domain.member.Gender;
import com.example.member.application.domain.member.Member;
import com.example.member.application.domain.member.PhoneNumber;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "members")
class MemberJpaEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(name = "phone_number", nullable = false)
    private String phoneNumber;

    @Column(nullable = false, length = 6)
    private String gender;

    @Column(name = "registered_at", nullable = false)
    private LocalDateTime registeredAt;

    protected MemberJpaEntity() {}

    MemberJpaEntity(Member member) {
        id = member.getId();
        name = member.getName();
        phoneNumber = member.getPhoneNumber().value();
        gender = member.getGender().name();
        registeredAt = LocalDateTime.ofInstant(member.getRegisteredAt(), ZoneOffset.UTC)
                .truncatedTo(ChronoUnit.MICROS);
    }

    Member toDomain() {
        return Member.of(
                id, name, new PhoneNumber(phoneNumber), Gender.valueOf(gender), registeredAt.toInstant(ZoneOffset.UTC));
    }
}
