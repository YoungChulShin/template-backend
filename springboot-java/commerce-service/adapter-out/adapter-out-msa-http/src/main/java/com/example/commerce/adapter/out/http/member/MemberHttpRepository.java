package com.example.commerce.adapter.out.http.member;

import com.example.commerce.application.error.OrderMemberLookupException;
import com.example.commerce.application.port.out.member.OrderMemberRepository;
import java.util.Optional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

class MemberHttpRepository implements OrderMemberRepository {
    private final RestClient client;

    MemberHttpRepository(RestClient client) {
        this.client = client;
    }

    @Override
    public Optional<String> findPhoneNumber(long memberId) {
        try {
            var response = client.get()
                    .uri("/api/v1/members/{memberId}", memberId)
                    .retrieve()
                    .body(MemberResponse.class);
            if (response == null
                    || response.phoneNumber() == null
                    || response.phoneNumber().isBlank()) {
                throw new OrderMemberLookupException();
            }

            return Optional.of(response.phoneNumber());
        } catch (HttpClientErrorException.NotFound exception) {
            return Optional.empty();
        } catch (RestClientException exception) {
            throw new OrderMemberLookupException(exception);
        }
    }

    private record MemberResponse(String phoneNumber) {}
}
