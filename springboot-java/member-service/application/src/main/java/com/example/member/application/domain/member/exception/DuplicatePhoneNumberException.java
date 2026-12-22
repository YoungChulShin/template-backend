package com.example.member.application.domain.member.exception;

import com.example.member.application.support.error.ErrorCode;

public class DuplicatePhoneNumberException extends RuntimeException {
    private static final ErrorCode ERROR_CODE = ErrorCode.DUPLICATE_PHONE_NUMBER;

    public DuplicatePhoneNumberException() {
        this(null);
    }

    public DuplicatePhoneNumberException(Throwable cause) {
        super(ERROR_CODE.getMessage(), cause);
    }

    public ErrorCode getErrorCode() {
        return ERROR_CODE;
    }
}
