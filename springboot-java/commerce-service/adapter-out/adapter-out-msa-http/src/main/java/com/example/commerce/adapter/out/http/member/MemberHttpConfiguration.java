package com.example.commerce.adapter.out.http.member;

import com.example.commerce.application.port.out.member.OrderMemberFinder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@AutoConfiguration
public class MemberHttpConfiguration {
    @Bean
    OrderMemberFinder orderMemberFinder(
            @Value("${commerce.member-service.base-url:http://127.0.0.1:8080}") String baseUrl) {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(3000);
        requestFactory.setReadTimeout(3000);

        return new MemberHttpFinder(RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build());
    }
}
