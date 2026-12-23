package com.example.commerce.bootstrap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.application.support.async.AsyncConfiguration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.annotation.Async;

@DisplayName("비동기 실행기 설정")
class AsyncConfigurationTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(TaskExecutionAutoConfiguration.class))
            .withUserConfiguration(AsyncConfiguration.class)
            .withBean(AsyncTasks.class);

    @Test
    @DisplayName("알림 실행기의 동시 실행 수를 바꿔도 기본 실행기의 상한은 바뀌지 않는다")
    void limitsEachExecutorSeparately() {
        contextRunner
                .withPropertyValues("commerce.async.notification.concurrency-limit=7")
                .run(context -> {
                    var notification =
                            context.getBean(AsyncConfiguration.NOTIFICATION_EXECUTOR, SimpleAsyncTaskExecutor.class);
                    var common = context.getBean("applicationTaskExecutor", SimpleAsyncTaskExecutor.class);

                    assertThat(notification.getConcurrencyLimit()).isEqualTo(7);
                    assertThat(common.getConcurrencyLimit()).isEqualTo(100);
                });
    }

    @Test
    @DisplayName("이름을 지정한 작업은 알림 실행기에서, 지정하지 않은 작업은 기본 실행기에서 가상 스레드로 실행한다")
    void selectsExecutorByName() {
        contextRunner.run(context -> {
            var tasks = context.getBean(AsyncTasks.class);

            var notification = tasks.notification().get(5, TimeUnit.SECONDS);
            var common = tasks.common().get(5, TimeUnit.SECONDS);

            assertThat(notification.getName()).startsWith("notification-");
            assertThat(common.getName()).startsWith("task-");
            assertThat(notification.isVirtual()).isTrue();
            assertThat(common.isVirtual()).isTrue();
        });
    }

    static class AsyncTasks {
        @Async(AsyncConfiguration.NOTIFICATION_EXECUTOR)
        CompletableFuture<Thread> notification() {
            return CompletableFuture.completedFuture(Thread.currentThread());
        }

        @Async
        CompletableFuture<Thread> common() {
            return CompletableFuture.completedFuture(Thread.currentThread());
        }
    }
}
