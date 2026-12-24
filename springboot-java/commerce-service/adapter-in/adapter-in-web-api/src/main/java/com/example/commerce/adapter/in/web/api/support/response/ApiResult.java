package com.example.commerce.adapter.in.web.api.support.response;

import com.example.commerce.application.support.error.ErrorCode;
import io.swagger.v3.oas.annotations.media.Schema;

/** 모든 API의 응답 본문. 성공하면 data를, 실패하면 error를 담는다. 성공과 실패는 HTTP 상태로도 구분한다. */
@Schema(description = "공통 응답", requiredProperties = "success")
public record ApiResult<T>(
        @Schema(description = "처리 성공 여부", example = "true") boolean success,

        @Schema(description = "성공한 결과. 실패했거나 돌려줄 값이 없으면 null")
        T data,

        @Schema(description = "실패한 이유. 성공하면 null") ErrorDetail error) {
    public static ApiResult<Void> ok() {
        return ok(null);
    }

    public static <T> ApiResult<T> ok(T data) {
        return new ApiResult<>(true, data, null);
    }

    public static ApiResult<Void> fail(ErrorCode errorCode) {
        return new ApiResult<>(false, null, new ErrorDetail(errorCode.getCode(), errorCode.getMessage()));
    }
}
