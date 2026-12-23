package com.example.commerce.application.support.async;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.task.SimpleAsyncTaskExecutorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.annotation.EnableAsync;

/** 비동기 작업의 실행기. 보호할 대상별로 실행기를 나누고 동시 실행 수를 따로 제한한다. */
@Configuration(proxyBeanMethods = false)
@EnableAsync
public class AsyncConfiguration {
    public static final String NOTIFICATION_EXECUTOR = "notificationExecutor";

    /** 주문 알림용. 알림 발송과 그에 필요한 회원 조회의 동시 요청 수를 제한한다. */
    @Bean(NOTIFICATION_EXECUTOR)
    SimpleAsyncTaskExecutor notificationExecutor(
            SimpleAsyncTaskExecutorBuilder builder,
            @Value("${commerce.async.notification.concurrency-limit}") int concurrencyLimit) {
        return builder.threadNamePrefix("notification-")
                .concurrencyLimit(concurrencyLimit)
                .build();
    }
}
