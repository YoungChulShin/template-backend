package com.example.member.adapter.driving.web.api.error;

import com.example.member.application.domain.member.DuplicatePhoneNumberException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class ApiExceptionHandler {
    @ExceptionHandler(DuplicatePhoneNumberException.class)
    ProblemDetail handleDuplicatePhoneNumber(DuplicatePhoneNumberException exception) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
        problem.setProperty("code", exception.getErrorCode().getCode());

        return problem;
    }
}
