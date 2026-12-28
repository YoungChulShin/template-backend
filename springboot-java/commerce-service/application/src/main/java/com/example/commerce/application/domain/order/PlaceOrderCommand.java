package com.example.commerce.application.domain.order;

import com.example.commerce.application.domain.shared.Money;
import java.util.List;

public record PlaceOrderCommand(long memberId, List<Item> items) {
    public record Item(long productId, String productName, Money orderPrice, int quantity) {}
}
