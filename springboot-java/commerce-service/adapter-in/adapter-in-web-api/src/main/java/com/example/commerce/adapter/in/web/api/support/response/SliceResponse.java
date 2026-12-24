package com.example.commerce.adapter.in.web.api.support.response;

import com.example.commerce.application.support.page.Slice;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.function.Function;

/** 전체 건수가 없는 목록. 더 보기나 무한 스크롤에 쓴다. */
@Schema(description = "더 보기 목록")
public record SliceResponse<T>(
        @Schema(description = "조회한 항목") List<T> content,

        @Schema(description = "다음 항목 존재 여부", example = "true")
        boolean hasNext) {
    public static <S, T> SliceResponse<T> of(Slice<S> slice, Function<S, T> mapper) {
        return new SliceResponse<>(slice.items().stream().map(mapper).toList(), slice.hasNext());
    }
}
