package com.example.commerce.adapter.in.web.api.support.error;

import com.example.commerce.adapter.in.web.api.support.auth.InvalidUserHeaderException;
import com.example.commerce.application.domain.order.exception.OrderConcurrentModificationException;
import com.example.commerce.application.domain.order.exception.OrderMemberLookupException;
import com.example.commerce.application.domain.order.exception.OrderMemberNotFoundException;
import com.example.commerce.application.domain.order.exception.OrderNotFoundException;
import com.example.commerce.application.domain.order.exception.OrderStatusNotAllowedException;
import com.example.commerce.application.domain.product.exception.InsufficientStockException;
import com.example.commerce.application.domain.product.exception.ProductNotFoundException;
import com.example.commerce.application.domain.product.exception.ProductNotOnSaleException;
import com.example.commerce.application.support.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class,
        MissingRequestHeaderException.class,
        InvalidUserHeaderException.class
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

    @ExceptionHandler(OrderNotFoundException.class)
    ApiProblemDetail handleOrderNotFound(OrderNotFoundException exception) {
        return new ApiProblemDetail(HttpStatus.NOT_FOUND, exception.getErrorCode());
    }

    @ExceptionHandler(OrderStatusNotAllowedException.class)
    ApiProblemDetail handleOrderStatusNotAllowed(OrderStatusNotAllowedException exception) {
        return new ApiProblemDetail(HttpStatus.CONFLICT, exception.getErrorCode());
    }

    @ExceptionHandler(OrderConcurrentModificationException.class)
    ApiProblemDetail handleOrderConcurrentModification(OrderConcurrentModificationException exception) {
        return new ApiProblemDetail(HttpStatus.CONFLICT, exception.getErrorCode());
    }

    @ExceptionHandler(OrderMemberNotFoundException.class)
    ApiProblemDetail handleOrderMemberNotFound(OrderMemberNotFoundException exception) {
        return new ApiProblemDetail(HttpStatus.NOT_FOUND, exception.getErrorCode());
    }

    @ExceptionHandler(ProductNotOnSaleException.class)
    ApiProblemDetail handleProductNotOnSale(ProductNotOnSaleException exception) {
        return new ApiProblemDetail(HttpStatus.CONFLICT, exception.getErrorCode());
    }

    @ExceptionHandler(InsufficientStockException.class)
    ApiProblemDetail handleInsufficientStock(InsufficientStockException exception) {
        return new ApiProblemDetail(HttpStatus.CONFLICT, exception.getErrorCode());
    }

    @ExceptionHandler(OrderMemberLookupException.class)
    ApiProblemDetail handleOrderMemberLookupFailure(OrderMemberLookupException exception) {
        return new ApiProblemDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getErrorCode());
    }
}
