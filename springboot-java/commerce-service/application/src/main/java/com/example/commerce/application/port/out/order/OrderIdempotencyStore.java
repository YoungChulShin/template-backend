package com.example.commerce.application.port.out.order;

/** 같은 주문 요청을 한 번만 처리하도록 회원별 요청 키를 보관한다. */
public interface OrderIdempotencyStore {
    /**
     * 처음 온 키면 저장하고 true, 이미 있는 키면 false를 반환한다. 같은 키가 동시에 와도 한 요청만 true를 받는다.
     *
     * <p>저장할 수 없으면 OrderIdempotencyUnavailableException을 던진다.
     */
    boolean store(long memberId, String idempotencyKey);

    /** 지우지 못해도 예외를 던지지 않는다. */
    void remove(long memberId, String idempotencyKey);
}
