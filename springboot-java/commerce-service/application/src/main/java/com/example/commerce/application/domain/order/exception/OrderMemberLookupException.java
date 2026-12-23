package com.example.commerce.application.domain.order.exception;

import com.example.commerce.application.support.error.ErrorCode;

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
