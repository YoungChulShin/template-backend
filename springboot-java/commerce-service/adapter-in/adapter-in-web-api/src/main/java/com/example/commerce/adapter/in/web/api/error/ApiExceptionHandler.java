package com.example.commerce.adapter.in.web.api.error;

import com.example.commerce.application.domain.error.ErrorCode;
import com.example.commerce.application.domain.product.ProductConcurrentModificationException;
import com.example.commerce.application.domain.product.ProductNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class
    })
    ApiProblemDetail handleInvalidRequest() {
        return new ApiProblemDetail(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ApiProblemDetail handleInvalidParameters(HandlerMethodValidationException exception) {
        if (exception.isForReturnValue()) {
            throw exception;
        }

        return handleInvalidRequest();
    }

    @ExceptionHandler(ProductNotFoundException.class)
    ApiProblemDetail handleProductNotFound(ProductNotFoundException exception) {
        return new ApiProblemDetail(HttpStatus.NOT_FOUND, exception.getErrorCode());
    }

    @ExceptionHandler(ProductConcurrentModificationException.class)
    ApiProblemDetail handleProductConcurrentModification(ProductConcurrentModificationException exception) {
        return new ApiProblemDetail(HttpStatus.CONFLICT, exception.getErrorCode());
    }
}
