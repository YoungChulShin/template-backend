package com.example.commerce.application.domain.order;

import com.example.commerce.application.domain.error.ErrorCode;

public class OrderNotFoundException extends RuntimeException {
    private static final ErrorCode ERROR_CODE = ErrorCode.ORDER_NOT_FOUND;

    public OrderNotFoundException() {
        super(ERROR_CODE.getMessage());
    }

    public ErrorCode getErrorCode() {
        return ERROR_CODE;
    }
}
