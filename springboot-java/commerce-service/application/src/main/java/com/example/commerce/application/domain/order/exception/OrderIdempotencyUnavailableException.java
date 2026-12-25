package com.example.commerce.application.domain.order.exception;

import com.example.commerce.application.support.error.ErrorCode;

public class OrderIdempotencyUnavailableException extends RuntimeException {
    private static final ErrorCode ERROR_CODE = ErrorCode.ORDER_IDEMPOTENCY_UNAVAILABLE;

    public OrderIdempotencyUnavailableException(Throwable cause) {
        super(ERROR_CODE.getMessage(), cause);
    }

    public ErrorCode getErrorCode() {
        return ERROR_CODE;
    }
}
