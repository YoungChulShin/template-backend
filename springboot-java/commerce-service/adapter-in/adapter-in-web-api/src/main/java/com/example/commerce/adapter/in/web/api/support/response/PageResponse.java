package com.example.commerce.adapter.in.web.api.support.response;

import com.example.commerce.application.support.page.Page;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.function.Function;

/** 전체 건수를 포함한 목록. 페이지 번호로 이동하는 화면에 쓴다. */
@Schema(description = "페이지 목록")
public record PageResponse<T>(
        @Schema(description = "현재 페이지의 항목") List<T> content,

        @Schema(description = "0부터 시작하는 현재 페이지 번호", example = "0")
        int currentPage,

        @Schema(description = "전체 페이지 수", example = "3") int totalPages,

        @Schema(description = "조회 조건에 해당하는 전체 항목 수", example = "42")
        long totalElements,

        @Schema(description = "요청한 페이지 크기", example = "20") int size,

        @Schema(description = "다음 페이지 존재 여부", example = "true")
        boolean hasNext,

        @Schema(description = "이전 페이지 존재 여부", example = "false")
        boolean hasPrevious) {
    public static <S, T> PageResponse<T> of(Page<S> page, Function<S, T> mapper) {
        var totalPages = Math.toIntExact(Math.ceilDiv(page.totalElements(), (long) page.size()));

        return new PageResponse<>(
                page.items().stream().map(mapper).toList(),
                page.page(),
                totalPages,
                page.totalElements(),
                page.size(),
                page.page() + 1 < totalPages,
                page.page() > 0);
    }
}
