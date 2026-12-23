package com.example.commerce.application.service.order;

import com.example.commerce.application.domain.order.event.OrderCanceled;
import com.example.commerce.application.domain.order.event.OrderShipped;
import com.example.commerce.application.port.out.member.Member;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.application.port.out.notification.OrderNotificationSender;
import com.example.commerce.application.support.async.AsyncConfiguration;
import java.util.function.BiConsumer;
import lombok.RequiredArgsConstructor;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 주문 변경이 커밋된 뒤 별도 스레드에서 알림을 보낸다. 알림 실패는 주문 처리 결과에 영향을 주지 않고 로그로만 남긴다.
 * 보내기 전에 서버가 비정상 종료되면 알림은 유실된다.
 */
@Service
@RequiredArgsConstructor
public class OrderNotificationService {
    private static final Log log = LogFactory.getLog(OrderNotificationService.class);

    private final OrderNotificationSender sender;
    private final MemberClient memberClient;

    @Async(AsyncConfiguration.NOTIFICATION_EXECUTOR)
    @TransactionalEventListener
    void sendOrderPlaced(OrderPlacedNotification event) {
        var orderId = event.getPayload().orderId();

        try {
            sender.sendOrderPlaced(orderId, event.phoneNumber());
        } catch (RuntimeException exception) {
            log.warn("주문 완료 알림을 보내지 못했습니다. 주문 ID " + orderId, exception);
        }
    }

    @Async(AsyncConfiguration.NOTIFICATION_EXECUTOR)
    @TransactionalEventListener
    void sendOrderShipped(OrderShipped event) {
        sendToMember(event.orderId(), event.memberId(), "발송 알림", sender::sendOrderShipped);
    }

    @Async(AsyncConfiguration.NOTIFICATION_EXECUTOR)
    @TransactionalEventListener
    void sendOrderCanceled(OrderCanceled event) {
        sendToMember(event.orderId(), event.memberId(), "취소 문자", sender::sendOrderCanceled);
    }

    /** 주문자 휴대폰 번호를 조회해 보낸다. 운영자 처리처럼 주문 시점에 번호를 받아 두지 않은 알림에 사용한다. */
    private void sendToMember(long orderId, long memberId, String notification, BiConsumer<Long, String> send) {
        try {
            memberClient
                    .find(memberId)
                    .map(Member::phoneNumber)
                    .ifPresentOrElse(
                            phoneNumber -> send.accept(orderId, phoneNumber),
                            () -> log.warn("주문자를 찾지 못해 " + notification + "을 보내지 못했습니다. 주문 ID " + orderId));
        } catch (RuntimeException exception) {
            log.warn(notification + "을 보내지 못했습니다. 주문 ID " + orderId, exception);
        }
    }
}
