package com.example.member.application.domain.member;

import java.time.Instant;

public record Member(String name, PhoneNumber phoneNumber, Gender gender, Instant registeredAt) {}
