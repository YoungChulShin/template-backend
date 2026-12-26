package com.example.commerce.adapter.out.http.member;

import com.example.commerce.application.port.out.member.MemberClient;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.service.HttpServiceClientAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.web.service.registry.ImportHttpServices;

@AutoConfiguration(before = HttpServiceClientAutoConfiguration.class)
@EnableResilientMethods
@ImportHttpServices(group = MemberHttpConfiguration.MEMBER, types = MemberHttpApi.class)
public class MemberHttpConfiguration {
    /** spring.http.serviceclient와 resilience4j.circuitbreaker.instances에 적은 이름 */
    static final String MEMBER = "member";

    @Bean
    MemberClient memberClient(MemberHttpApi memberHttpApi, CircuitBreakerRegistry circuitBreakers) {
        // circuitBreaker(name)은 설정에 없는 이름이어도 기본값으로 만들어 오타를 알 수 없다.
        var circuitBreaker = circuitBreakers
                .find(MEMBER)
                .orElseThrow(() ->
                        new IllegalStateException("resilience4j.circuitbreaker.instances." + MEMBER + " 설정은 필수입니다."));

        return new MemberHttpClient(memberHttpApi, circuitBreaker);
    }
}
