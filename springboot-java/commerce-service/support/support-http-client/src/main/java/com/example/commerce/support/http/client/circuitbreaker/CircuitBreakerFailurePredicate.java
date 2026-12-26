package com.example.commerce.support.http.client.circuitbreaker;

import java.util.function.Predicate;
import org.springframework.web.client.HttpClientErrorException;

/** 서킷 브레이커가 실패로 셀 예외. 404는 상대 서비스의 정상 응답이므로 성공으로 센다. */
public class CircuitBreakerFailurePredicate implements Predicate<Throwable> {
    @Override
    public boolean test(Throwable exception) {
        return !(exception instanceof HttpClientErrorException.NotFound);
    }
}
