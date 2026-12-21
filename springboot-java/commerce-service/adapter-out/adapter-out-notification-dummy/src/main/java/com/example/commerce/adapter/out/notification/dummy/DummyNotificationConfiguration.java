package com.example.commerce.adapter.out.notification.dummy;

import com.example.commerce.application.port.out.notification.OrderNotificationSender;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
public class DummyNotificationConfiguration {
    private static final Log log = LogFactory.getLog(DummyNotificationConfiguration.class);

    @Bean
    OrderNotificationSender dummyOrderNotificationSender() {
        return new OrderNotificationSender() {
            @Override
            public void sendOrderPlaced(long orderId, String phoneNumber) {
                log.info("주문 완료 알림톡 발송을 모의 처리했습니다. 주문 ID " + orderId);
            }

            @Override
            public void sendOrderShipped(long orderId, String phoneNumber) {
                log.info("발송 알림톡 발송을 모의 처리했습니다. 주문 ID " + orderId);
            }

            @Override
            public void sendOrderCanceled(long orderId, String phoneNumber) {
                log.info("주문 취소 문자 발송을 모의 처리했습니다. 주문 ID " + orderId);
            }
        };
    }
}
