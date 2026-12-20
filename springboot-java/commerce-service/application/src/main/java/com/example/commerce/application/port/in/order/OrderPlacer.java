package com.example.commerce.application.port.in.order;

import com.example.commerce.application.domain.order.Order;

/** 주문하기 */
public interface OrderPlacer {
    Order place(OrderPlacementCommand command);
}
