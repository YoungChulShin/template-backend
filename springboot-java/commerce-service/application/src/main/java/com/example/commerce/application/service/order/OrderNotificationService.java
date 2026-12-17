package com.example.commerce.application.service.order;

import com.example.commerce.application.port.out.notification.OrderNotificationSender;
import lombok.RequiredArgsConstructor;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
@RequiredArgsConstructor
public class OrderNotificationService {
    private static final Log log = LogFactory.getLog(OrderNotificationService.class);

    private final OrderNotificationSender sender;

    @TransactionalEventListener
    void sendOrderPlaced(OrderPlacedNotification event) {
        var orderId = event.getPayload().orderId();

        try {
            sender.sendOrderPlaced(orderId, event.phoneNumber());
        } catch (RuntimeException exception) {
            log.warn("주문 완료 알림을 보내지 못했습니다. 주문 ID " + orderId, exception);
        }
    }
}
