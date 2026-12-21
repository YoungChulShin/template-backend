package com.example.commerce.application.port.in.order;

/** 주문 취소 */
public interface OrderCanceler {
    /** 요청한 회원의 주문 완료 상태 주문을 취소하고 재고를 복원한다. 다른 회원의 주문은 없는 주문과 같게 취급한다. */
    void cancel(long orderId, long memberId);
}
