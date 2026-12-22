package com.example.commerce.application.domain.product.exception;

import com.example.commerce.application.support.error.ErrorCode;

public class InsufficientStockException extends RuntimeException {
    private static final ErrorCode ERROR_CODE = ErrorCode.INSUFFICIENT_STOCK;

    public InsufficientStockException() {
        super(ERROR_CODE.getMessage());
    }

    public ErrorCode getErrorCode() {
        return ERROR_CODE;
    }
}
