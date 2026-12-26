package com.example.commerce.adapter.out.http.member;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.commerce.application.domain.order.exception.OrderMemberLookupException;
import com.example.commerce.application.port.out.member.MemberClient;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

class MemberHttpClientTest {
    @ParameterizedTest
    @EmptySource
    @ValueSource(
            strings = {
                "{\"data\":null}",
                "{\"data\":{\"id\":42}}",
                "{\"data\":{\"id\":42,\"phoneNumber\":\"   \"}}",
                "{\"id\":42,\"phoneNumber\":\"01012345678\"}"
            })
    @DisplayName("회원 응답 본문이 비어 있거나 휴대폰 번호가 누락 또는 공백이면 조회 실패로 처리한다")
    void rejectsMemberResponseWithoutPhoneNumber(String responseBody) {
        var builder = RestClient.builder().baseUrl("http://localhost");
        var memberServer = MockRestServiceServer.bindTo(builder).build();
        var memberHttpApi = HttpServiceProxyFactory.builderFor(RestClientAdapter.create(builder.build()))
                .build()
                .createClient(MemberHttpApi.class);
        MemberClient memberClient = new MemberHttpClient(memberHttpApi, CircuitBreaker.ofDefaults("member"));

        memberServer
                .expect(requestTo("http://localhost/api/v1/members/42"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(responseBody, MediaType.APPLICATION_JSON));

        assertThatExceptionOfType(OrderMemberLookupException.class).isThrownBy(() -> memberClient.find(42L));
        memberServer.verify();
    }
}
