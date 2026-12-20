package com.example.commerce.application.port.in.order;

import com.example.commerce.application.domain.order.Order;

/** 주문 조회 */
public interface OrderFinder {
    /** 요청한 회원의 주문만 반환한다. 다른 회원의 주문은 없는 주문과 같게 취급한다. */
    Order find(long orderId, long memberId);
}
