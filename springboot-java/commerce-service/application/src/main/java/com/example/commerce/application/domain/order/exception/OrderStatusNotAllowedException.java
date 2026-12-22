package com.example.commerce.application.domain.order.exception;

import com.example.commerce.application.support.error.ErrorCode;

public class OrderStatusNotAllowedException extends RuntimeException {
    private static final ErrorCode ERROR_CODE = ErrorCode.ORDER_STATUS_NOT_ALLOWED;

    public OrderStatusNotAllowedException() {
        super(ERROR_CODE.getMessage());
    }

    public ErrorCode getErrorCode() {
        return ERROR_CODE;
    }
}
