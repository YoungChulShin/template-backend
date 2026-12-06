package com.example.commerce.adapter.driving.web.api.error;

import com.example.commerce.application.domain.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ApiProblemDetail handleInvalidRequest() {
        return new ApiProblemDetail(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST);
    }
}
