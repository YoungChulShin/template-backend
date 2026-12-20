package com.example.commerce.application.support.page;

/** 건너뛸 행 수와 최대 조회 건수 */
public record OffsetLimit(int offset, int limit) {
    public OffsetLimit {
        if (offset < 0) {
            throw new IllegalArgumentException("건너뛸 행 수는 0 이상이어야 합니다.");
        }

        if (limit < 1) {
            throw new IllegalArgumentException("최대 조회 건수는 1 이상이어야 합니다.");
        }
    }
}
