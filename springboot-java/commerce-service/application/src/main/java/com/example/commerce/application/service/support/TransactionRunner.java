package com.example.commerce.application.service.support;

import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@RequiredArgsConstructor
public class TransactionRunner {
    private final TransactionTemplate transaction;

    public <T> T run(Supplier<T> action) {
        return transaction.execute(status -> action.get());
    }
}
