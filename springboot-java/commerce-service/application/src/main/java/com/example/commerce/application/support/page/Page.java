package com.example.commerce.application.support.page;

import java.util.List;

/** 전체 건수를 포함한 페이지 조회 결과 */
public record Page<T>(List<T> items, int page, int size, long totalElements) {
    public Page {
        items = List.copyOf(items);
    }
}
