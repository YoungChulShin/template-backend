package com.example.member.application.port.driving.member;

import com.example.member.application.domain.member.Gender;

public record RegisterMemberCommand(String name, String phoneNumber, Gender gender) {}
