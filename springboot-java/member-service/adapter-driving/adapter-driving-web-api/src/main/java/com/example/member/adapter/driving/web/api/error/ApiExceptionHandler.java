package com.example.member.adapter.driving.web.api.error;

import com.example.member.application.domain.error.ErrorCode;
import com.example.member.application.domain.member.DuplicatePhoneNumberException;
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

    @ExceptionHandler(DuplicatePhoneNumberException.class)
    ApiProblemDetail handleDuplicatePhoneNumber(DuplicatePhoneNumberException exception) {
        return new ApiProblemDetail(HttpStatus.CONFLICT, exception.getErrorCode());
    }
}
