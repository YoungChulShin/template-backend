package com.example.commerce.adapter.out.http.member;

import com.example.commerce.application.port.out.member.OrderMemberFinder;
import java.util.Optional;
import org.springframework.util.Assert;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

class MemberHttpFinder implements OrderMemberFinder {
    private final RestClient client;

    MemberHttpFinder(RestClient client) {
        this.client = client;
    }

    @Override
    public Optional<String> findPhoneNumber(long memberId) {
        try {
            var response = client.get()
                    .uri("/api/v1/members/{memberId}", memberId)
                    .retrieve()
                    .body(MemberResponse.class);
            Assert.state(
                    response != null
                            && response.phoneNumber() != null
                            && !response.phoneNumber().isBlank(),
                    "회원 조회 응답에 알림 수신 번호가 없습니다.");

            return Optional.of(response.phoneNumber());
        } catch (HttpClientErrorException.NotFound exception) {
            return Optional.empty();
        }
    }

    private record MemberResponse(String phoneNumber) {}
}
