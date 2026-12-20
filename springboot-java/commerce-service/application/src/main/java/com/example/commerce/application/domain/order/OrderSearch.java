package com.example.commerce.application.domain.order;

import java.util.Optional;
import org.springframework.util.Assert;

public record OrderSearch(long memberId, Optional<OrderStatus> status, int page, int size) {
    public static final int MAX_SIZE = 100;
    public static final int MAX_PAGE = Integer.MAX_VALUE / MAX_SIZE;

    public OrderSearch {
        Assert.isTrue(memberId > 0, "주문자 ID는 0보다 커야 합니다.");
        Assert.notNull(status, "주문 상태 필터는 Optional로 전달해야 합니다.");
        Assert.isTrue(page >= 0 && page <= MAX_PAGE, "주문 목록 페이지가 허용 범위를 벗어났습니다.");
        Assert.isTrue(size >= 1 && size <= MAX_SIZE, "주문 목록 페이지 크기는 1 이상 100 이하여야 합니다.");
    }
}
