package com.example.commerce.application.port.in.order;

import java.util.List;
import org.springframework.util.Assert;

public record OrderPlacementCommand(List<Item> items) {
    public static final int MAX_ITEMS = 100;

    public OrderPlacementCommand {
        Assert.notEmpty(items, "주문항목은 한 개 이상이어야 합니다.");
        Assert.isTrue(items.size() <= MAX_ITEMS, "주문항목은 100개 이하여야 합니다.");
        Assert.noNullElements(items, "주문항목은 필수입니다.");

        items = List.copyOf(items);
    }

    public record Item(long productId, int quantity) {
        public Item {
            Assert.isTrue(productId > 0, "상품 ID는 0보다 커야 합니다.");

            Assert.isTrue(quantity > 0, "주문 수량은 1 이상이어야 합니다.");
        }
    }
}
