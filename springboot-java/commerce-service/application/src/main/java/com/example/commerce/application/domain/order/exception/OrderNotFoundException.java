package com.example.commerce.application.domain.order.exception;

import com.example.commerce.application.support.error.ErrorCode;

public class OrderNotFoundException extends RuntimeException {
    private static final ErrorCode ERROR_CODE = ErrorCode.ORDER_NOT_FOUND;

    public OrderNotFoundException() {
        super(ERROR_CODE.getMessage());
    }

    public ErrorCode getErrorCode() {
        return ERROR_CODE;
    }
}
