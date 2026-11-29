package com.example.member.application.domain.member;

import org.springframework.util.Assert;

public record PhoneNumber(String value) {
    public PhoneNumber {
        Assert.notNull(value, "Phone number is required");

        value = value.replace("-", "");
        if (!value.matches("[0-9]+")) {
            throw new IllegalArgumentException("Phone number must contain only ASCII digits after removing hyphens");
        }
    }
}
