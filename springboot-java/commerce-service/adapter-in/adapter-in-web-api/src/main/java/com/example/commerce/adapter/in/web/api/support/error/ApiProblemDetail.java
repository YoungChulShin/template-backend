package com.example.commerce.adapter.in.web.api.support.error;

import com.example.commerce.application.support.error.ErrorCode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

@Getter
@Schema(requiredProperties = {"status", "code", "detail"})
public final class ApiProblemDetail extends ProblemDetail {
    @Schema(description = "클라이언트가 오류를 구분할 때 사용하는 코드")
    private final String code;

    ApiProblemDetail(HttpStatus status, ErrorCode errorCode) {
        super(status.value());
        this.code = errorCode.getCode();
        setDetail(errorCode.getMessage());
    }
}
