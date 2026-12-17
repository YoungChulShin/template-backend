package com.example.commerce.application.service.order;

import com.example.commerce.application.domain.order.event.OrderPlaced;
import org.springframework.context.PayloadApplicationEvent;
import org.springframework.core.ResolvableType;

final class OrderPlacedNotification extends PayloadApplicationEvent<OrderPlaced> {
    private final String phoneNumber;

    OrderPlacedNotification(Object source, OrderPlaced orderPlaced, String phoneNumber) {
        super(source, orderPlaced);
        this.phoneNumber = phoneNumber;
    }

    String phoneNumber() {
        return phoneNumber;
    }

    @Override
    public ResolvableType getResolvableType() {
        // 페이로드 타입은 상위 클래스 선언에서 확인할 수 있다.
        return ResolvableType.forClass(OrderPlacedNotification.class);
    }
}
