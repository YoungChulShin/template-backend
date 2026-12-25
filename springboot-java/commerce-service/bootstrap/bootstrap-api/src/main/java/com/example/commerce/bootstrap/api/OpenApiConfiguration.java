package com.example.commerce.bootstrap.api;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

@Configuration(proxyBeanMethods = false)
class OpenApiConfiguration {
    @Bean
    OpenAPI commerceOpenApi(@Value("classpath:api-docs/CHANGELOG.md") Resource changelog) throws IOException {
        return new OpenAPI()
                .info(new Info()
                        .title("상품·주문 서비스 API")
                        .version("0.18.0")
                        .description(changelog.getContentAsString(StandardCharsets.UTF_8)));
    }
}
