package com.example.commerce.application.port.in.order;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderSearch;
import com.example.commerce.application.domain.order.OrderSummary;
import com.example.commerce.application.domain.user.User;
import com.example.commerce.application.support.page.Page;

/** 회원의 주문 조회 */
public interface OrderFinder {
    /** 요청한 회원의 주문만 반환한다. 다른 회원의 주문은 없는 주문과 같게 취급한다. */
    Order find(User user, long orderId);

    /** 요청한 회원의 주문을 최신순으로 반환한다. */
    Page<OrderSummary> findAll(User user, OrderSearch search);
}
