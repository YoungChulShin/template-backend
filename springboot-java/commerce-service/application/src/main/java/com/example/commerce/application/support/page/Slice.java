package com.example.commerce.application.support.page;

import java.util.List;

/** 조회한 항목과 다음 묶음의 존재 여부 */
public record Slice<T>(List<T> items, boolean hasNext) {
    public Slice {
        items = List.copyOf(items);
    }
}
