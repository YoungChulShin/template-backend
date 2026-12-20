package com.example.commerce.application.service.order;

import com.example.commerce.application.domain.order.event.OrderShipped;
import com.example.commerce.application.port.out.member.Member;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.application.port.out.notification.OrderNotificationSender;
import lombok.RequiredArgsConstructor;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

/** 주문 변경이 커밋된 뒤 알림을 보낸다. 알림 실패는 주문 처리 결과에 영향을 주지 않고 로그로만 남긴다. */
@Service
@RequiredArgsConstructor
public class OrderNotificationService {
    private static final Log log = LogFactory.getLog(OrderNotificationService.class);

    private final OrderNotificationSender sender;
    private final MemberClient memberClient;

    @TransactionalEventListener
    void sendOrderPlaced(OrderPlacedNotification event) {
        var orderId = event.getPayload().orderId();

        try {
            sender.sendOrderPlaced(orderId, event.phoneNumber());
        } catch (RuntimeException exception) {
            log.warn("주문 완료 알림을 보내지 못했습니다. 주문 ID " + orderId, exception);
        }
    }

    @TransactionalEventListener
    void sendOrderShipped(OrderShipped event) {
        try {
            memberClient
                    .find(event.memberId())
                    .map(Member::phoneNumber)
                    .ifPresentOrElse(
                            phoneNumber -> sender.sendOrderShipped(event.orderId(), phoneNumber),
                            () -> log.warn("주문자를 찾지 못해 발송 알림을 보내지 못했습니다. 주문 ID " + event.orderId()));
        } catch (RuntimeException exception) {
            log.warn("발송 알림을 보내지 못했습니다. 주문 ID " + event.orderId(), exception);
        }
    }
}
