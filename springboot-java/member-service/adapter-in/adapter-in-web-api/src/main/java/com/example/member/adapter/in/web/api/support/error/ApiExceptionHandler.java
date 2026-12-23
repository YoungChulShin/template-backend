package com.example.member.adapter.in.web.api.support.error;

import com.example.member.application.domain.member.exception.DuplicatePhoneNumberException;
import com.example.member.application.domain.member.exception.MemberNotFoundException;
import com.example.member.application.support.error.ErrorCode;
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

    @ExceptionHandler(MemberNotFoundException.class)
    ApiProblemDetail handleMemberNotFound(MemberNotFoundException exception) {
        return new ApiProblemDetail(HttpStatus.NOT_FOUND, exception.getErrorCode());
    }

    @ExceptionHandler(DuplicatePhoneNumberException.class)
    ApiProblemDetail handleDuplicatePhoneNumber(DuplicatePhoneNumberException exception) {
        return new ApiProblemDetail(HttpStatus.CONFLICT, exception.getErrorCode());
    }
}
