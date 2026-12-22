package com.example.commerce.adapter.out.http.member;

import com.example.commerce.application.domain.order.exception.OrderMemberLookupException;
import com.example.commerce.application.port.out.member.Member;
import com.example.commerce.application.port.out.member.MemberClient;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

@RequiredArgsConstructor
class MemberHttpClient implements MemberClient {
    private final MemberHttpApi memberHttpApi;

    @Override
    public Optional<Member> find(long memberId) {
        try {
            var response = memberHttpApi.find(memberId);

            if (response == null
                    || response.id() != memberId
                    || response.phoneNumber() == null
                    || response.phoneNumber().isBlank()) {
                throw new OrderMemberLookupException();
            }

            return Optional.of(new Member(response.id(), response.phoneNumber()));
        } catch (HttpClientErrorException.NotFound exception) {
            return Optional.empty();
        } catch (RestClientException exception) {
            throw new OrderMemberLookupException(exception);
        }
    }
}
