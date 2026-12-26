package com.example.commerce.adapter.out.http.member;

import com.example.commerce.application.domain.order.exception.OrderMemberLookupException;
import com.example.commerce.application.port.out.member.Member;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.application.support.cache.CacheManagers;
import com.example.commerce.application.support.cache.CacheNames;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.resilience.InvocationRejectedException;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

@RequiredArgsConstructor
class MemberHttpClient implements MemberClient {
    private final MemberHttpApi memberHttpApi;
    private final CircuitBreaker circuitBreaker;

    /** 찾은 회원만 캐시한다. 없는 회원까지 캐시하면 방금 가입한 회원이 주문하지 못할 수 있다. */
    @Override
    @Cacheable(cacheManager = CacheManagers.LOCAL, cacheNames = CacheNames.MEMBER, unless = "#result == null")
    public Optional<Member> find(long memberId) {
        try {
            var result = circuitBreaker.executeSupplier(() -> memberHttpApi.find(memberId));
            var response = result == null ? null : result.data();

            if (response == null
                    || response.id() != memberId
                    || response.phoneNumber() == null
                    || response.phoneNumber().isBlank()) {
                throw new OrderMemberLookupException();
            }

            return Optional.of(new Member(response.id(), response.phoneNumber()));
        } catch (HttpClientErrorException.NotFound exception) {
            return Optional.empty();
        } catch (RestClientException | CallNotPermittedException | InvocationRejectedException exception) {
            throw new OrderMemberLookupException(exception);
        }
    }
}
