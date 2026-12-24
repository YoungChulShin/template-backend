package com.example.commerce.adapter.in.web.api.support.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(
        description = "실패한 이유",
        requiredProperties = {"code", "message"})
public record ErrorDetail(
        @Schema(description = "클라이언트가 오류를 구분할 때 사용하는 코드", example = "INVALID_REQUEST")
        String code,

        @Schema(description = "사용자에게 보여 줄 수 있는 메시지", example = "요청 내용을 확인해 주세요.")
        String message) {}
