package com.example.member.application.domain.member.exception;

import com.example.member.application.support.error.ErrorCode;

public class MemberNotFoundException extends RuntimeException {
    private static final ErrorCode ERROR_CODE = ErrorCode.MEMBER_NOT_FOUND;

    public MemberNotFoundException() {
        super(ERROR_CODE.getMessage());
    }

    public ErrorCode getErrorCode() {
        return ERROR_CODE;
    }
}
