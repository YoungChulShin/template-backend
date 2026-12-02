package com.example.member.adapter.driving.web.api.error;

import com.example.member.application.domain.error.ErrorCode;
import com.example.member.application.domain.member.DuplicatePhoneNumberException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ProblemDetail handleInvalidRequest() {
        return problemDetail(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST);
    }

    @ExceptionHandler(DuplicatePhoneNumberException.class)
    ProblemDetail handleDuplicatePhoneNumber(DuplicatePhoneNumberException exception) {
        return problemDetail(HttpStatus.CONFLICT, exception.getErrorCode());
    }

    private ProblemDetail problemDetail(HttpStatus status, ErrorCode errorCode) {
        var problem = ProblemDetail.forStatusAndDetail(status, errorCode.getMessage());
        problem.setProperty("code", errorCode.getCode());

        return problem;
    }
}
