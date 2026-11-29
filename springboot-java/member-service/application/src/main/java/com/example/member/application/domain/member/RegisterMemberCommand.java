package com.example.member.application.domain.member;

public record RegisterMemberCommand(String name, PhoneNumber phoneNumber, Gender gender) {}
