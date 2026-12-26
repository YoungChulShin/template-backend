package com.example.commerce.adapter.out.http.member;

import com.example.commerce.adapter.out.http.member.MemberHttpApi.MemberFailure;
import com.example.commerce.adapter.out.http.member.MemberHttpApi.MemberResult;
import com.example.commerce.application.domain.order.exception.OrderMemberLookupException;
import com.example.commerce.application.port.out.member.Member;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.application.support.cache.CacheManagers;
import com.example.commerce.application.support.cache.CacheNames;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.resilience.InvocationRejectedException;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

@RequiredArgsConstructor
class MemberHttpClient implements MemberClient {
    private static final String MEMBER_NOT_FOUND = "MEMBER_NOT_FOUND";

    private final MemberHttpApi memberHttpApi;
    private final CircuitBreaker circuitBreaker;

    /** 찾은 회원만 캐시한다. 없는 회원까지 캐시하면 방금 가입한 회원이 주문하지 못할 수 있다. */
    @Override
    @Cacheable(cacheManager = CacheManagers.LOCAL, cacheNames = CacheNames.MEMBER, unless = "#result == null")
    public Optional<Member> find(long memberId) {
        try {
            var found = circuitBreaker.executeSupplier(() -> request(memberId));
            if (found.isEmpty()) {
                return Optional.empty();
            }

            var response = found.get().data();
            if (response == null
                    || response.id() != memberId
                    || response.phoneNumber() == null
                    || response.phoneNumber().isBlank()) {
                throw new OrderMemberLookupException();
            }

            return Optional.of(new Member(response.id(), response.phoneNumber()));
        } catch (RestClientException | CallNotPermittedException | InvocationRejectedException exception) {
            throw new OrderMemberLookupException(exception);
        }
    }

    private Optional<MemberResult> request(long memberId) {
        try {
            return Optional.of(Objects.requireNonNullElse(memberHttpApi.find(memberId), new MemberResult(null)));
        } catch (HttpClientErrorException.NotFound exception) {
            // 주소가 잘못돼도 404가 오므로 오류 코드로 없는 회원인지 구분한다.
            if (isMemberNotFound(exception)) {
                return Optional.empty();
            }
            throw exception;
        }
    }

    private static boolean isMemberNotFound(HttpClientErrorException.NotFound exception) {
        try {
            var failure = exception.getResponseBodyAs(MemberFailure.class);
            return failure != null
                    && failure.error() != null
                    && MEMBER_NOT_FOUND.equals(failure.error().code());
        } catch (RuntimeException unreadable) {
            return false;
        }
    }
}
