package com.example.member.application.domain.member;

public class DuplicatePhoneNumberException extends RuntimeException {
    public DuplicatePhoneNumberException() {
        this(null);
    }

    public DuplicatePhoneNumberException(Throwable cause) {
        super("이미 가입된 휴대폰 번호입니다.", cause);
    }
}
