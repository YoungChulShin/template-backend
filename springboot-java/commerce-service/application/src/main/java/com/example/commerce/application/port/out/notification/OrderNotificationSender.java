package com.example.commerce.application.port.out.notification;

/** 주문 알림 발송 */
public interface OrderNotificationSender {
    void sendOrderPlaced(long orderId, String phoneNumber);

    void sendOrderShipped(long orderId, String phoneNumber);

    void sendOrderCanceled(long orderId, String phoneNumber);
}
