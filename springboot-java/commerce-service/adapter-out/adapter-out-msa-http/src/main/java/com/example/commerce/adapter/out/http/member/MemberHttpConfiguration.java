package com.example.commerce.adapter.out.http.member;

import com.example.commerce.application.port.out.member.MemberClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.service.HttpServiceClientAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.service.registry.ImportHttpServices;

@AutoConfiguration(before = HttpServiceClientAutoConfiguration.class)
@ImportHttpServices(group = "member", types = MemberHttpApi.class)
public class MemberHttpConfiguration {
    @Bean
    MemberClient memberClient(MemberHttpApi memberHttpApi) {
        return new MemberHttpClient(memberHttpApi);
    }
}
