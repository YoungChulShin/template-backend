package com.example.commerce.application.domain.product;

import com.example.commerce.application.domain.error.ErrorCode;

public class ProductNotFoundException extends RuntimeException {
    private static final ErrorCode ERROR_CODE = ErrorCode.PRODUCT_NOT_FOUND;

    public ProductNotFoundException() {
        super(ERROR_CODE.getMessage());
    }

    public ErrorCode getErrorCode() {
        return ERROR_CODE;
    }
}
