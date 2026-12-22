package com.example.commerce.application.support.transaction;

import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 애플리케이션 서비스 메서드 안의 일부 구간을 트랜잭션으로 실행한다. */
@Component
@RequiredArgsConstructor
public class TransactionRunner {
    private final TransactionTemplate transaction;

    public <T> T run(Supplier<T> action) {
        return transaction.execute(status -> action.get());
    }
}
