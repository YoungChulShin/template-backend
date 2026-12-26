package com.example.commerce.support.http.client.circuitbreaker;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.core.registry.EntryAddedEvent;
import io.github.resilience4j.core.registry.EntryRemovedEvent;
import io.github.resilience4j.core.registry.EntryReplacedEvent;
import io.github.resilience4j.core.registry.RegistryEventConsumer;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/** 모든 서킷 브레이커의 상태 변경을 로그로 남긴다. */
@AutoConfiguration
public class CircuitBreakerLoggingConfiguration {
    private static final Log log = LogFactory.getLog(CircuitBreakerLoggingConfiguration.class);

    @Bean
    RegistryEventConsumer<CircuitBreaker> circuitBreakerStateLogger() {
        return new RegistryEventConsumer<>() {
            @Override
            public void onEntryAddedEvent(EntryAddedEvent<CircuitBreaker> event) {
                logStateTransitions(event.getAddedEntry());
            }

            @Override
            public void onEntryRemovedEvent(EntryRemovedEvent<CircuitBreaker> event) {}

            @Override
            public void onEntryReplacedEvent(EntryReplacedEvent<CircuitBreaker> event) {
                logStateTransitions(event.getNewEntry());
            }
        };
    }

    private static void logStateTransitions(CircuitBreaker circuitBreaker) {
        circuitBreaker.getEventPublisher().onStateTransition(event -> {
            var transition = event.getStateTransition();
            log.warn("서킷 브레이커 상태가 바뀌었습니다. " + event.getCircuitBreakerName() + ": " + transition.getFromState() + " -> "
                    + transition.getToState());
        });
    }
}
