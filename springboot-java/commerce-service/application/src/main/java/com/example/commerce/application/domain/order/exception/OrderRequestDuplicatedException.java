package com.example.commerce.application.domain.order.exception;

import com.example.commerce.application.support.error.ErrorCode;

public class OrderRequestDuplicatedException extends RuntimeException {
    private static final ErrorCode ERROR_CODE = ErrorCode.ORDER_REQUEST_DUPLICATED;

    public OrderRequestDuplicatedException() {
        super(ERROR_CODE.getMessage());
    }

    public ErrorCode getErrorCode() {
        return ERROR_CODE;
    }
}
