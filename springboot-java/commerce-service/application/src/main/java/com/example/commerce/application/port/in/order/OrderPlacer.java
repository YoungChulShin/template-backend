package com.example.commerce.application.port.in.order;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.user.User;

/** 주문하기 */
public interface OrderPlacer {
    /** 같은 회원이 같은 키로 다시 요청하면 OrderRequestDuplicatedException을 던진다. */
    Order place(User user, String idempotencyKey, OrderPlacementCommand command);
}
