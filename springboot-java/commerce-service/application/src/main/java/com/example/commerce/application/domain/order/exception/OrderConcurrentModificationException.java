package com.example.commerce.application.domain.order.exception;

import com.example.commerce.application.support.error.ErrorCode;

public class OrderConcurrentModificationException extends RuntimeException {
    private static final ErrorCode ERROR_CODE = ErrorCode.ORDER_CONCURRENT_MODIFICATION;

    public OrderConcurrentModificationException() {
        super(ERROR_CODE.getMessage());
    }

    public ErrorCode getErrorCode() {
        return ERROR_CODE;
    }
}
