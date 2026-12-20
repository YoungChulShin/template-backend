package com.example.commerce.application.error;

import com.example.commerce.application.domain.error.ErrorCode;

public class OrderMemberLookupException extends RuntimeException {
    private static final ErrorCode ERROR_CODE = ErrorCode.ORDER_MEMBER_LOOKUP_UNAVAILABLE;

    public OrderMemberLookupException() {
        super(ERROR_CODE.getMessage());
    }

    public OrderMemberLookupException(Throwable cause) {
        super(ERROR_CODE.getMessage(), cause);
    }

    public ErrorCode getErrorCode() {
        return ERROR_CODE;
    }
}
