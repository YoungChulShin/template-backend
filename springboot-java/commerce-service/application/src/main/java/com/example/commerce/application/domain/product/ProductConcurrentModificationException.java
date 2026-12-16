package com.example.commerce.application.domain.product;

import com.example.commerce.application.domain.error.ErrorCode;

public class ProductConcurrentModificationException extends RuntimeException {
    private static final ErrorCode ERROR_CODE = ErrorCode.PRODUCT_CONCURRENT_MODIFICATION;

    public ProductConcurrentModificationException(Throwable cause) {
        super(ERROR_CODE.getMessage(), cause);
    }

    public ErrorCode getErrorCode() {
        return ERROR_CODE;
    }
}
