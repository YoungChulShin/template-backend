package com.example.commerce.application.port.in.order;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.user.User;

/** 주문하기 */
public interface OrderPlacer {
    Order place(User user, OrderPlacementCommand command);
}
