package com.example.commerce.application.port.in.order;

import com.example.commerce.application.domain.order.Order;
import com.example.commerce.application.domain.order.OrderSearch;
import com.example.commerce.application.domain.order.OrderSummary;
import com.example.commerce.application.domain.user.User;
import com.example.commerce.application.support.page.Page;

/** 주문 조회 */
public interface OrderFinder {
    /** 주문자와 관계없이 주문을 반환한다. 운영자 처리와 주문 변경 유스케이스에서 사용한다. */
    Order find(long orderId);

    /** 요청한 회원의 주문만 반환한다. 다른 회원의 주문은 없는 주문과 같게 취급한다. */
    Order find(User user, long orderId);

    /** 요청한 회원의 주문을 최신순으로 반환한다. */
    Page<OrderSummary> findAll(User user, OrderSearch search);
}
