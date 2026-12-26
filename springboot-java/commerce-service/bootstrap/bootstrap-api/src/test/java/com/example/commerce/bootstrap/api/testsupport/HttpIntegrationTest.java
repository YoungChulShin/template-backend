package com.example.commerce.bootstrap.api.testsupport;

import com.example.commerce.bootstrap.api.CommerceApplication;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.ResolvableType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest(
        classes = CommerceApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        useMainMethod = SpringBootTest.UseMainMethod.ALWAYS)
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public abstract class HttpIntegrationTest {
    @Container
    protected static final MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Container
    protected static final GenericContainer<?> redis = new GenericContainer<>("redis:8-alpine").withExposedPorts(6379);

    @LocalServerPort
    private int port;

    protected RestTestClient client;

    @DynamicPropertySource
    static void configureMySql(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.writer.url", mysql::getJdbcUrl);
        properties.add("spring.datasource.writer.username", mysql::getUsername);
        properties.add("spring.datasource.writer.password", mysql::getPassword);
    }

    @DynamicPropertySource
    static void configureRedis(DynamicPropertyRegistry properties) {
        properties.add("spring.data.redis.host", redis::getHost);
        properties.add("spring.data.redis.port", redis::getFirstMappedPort);
    }

    @BeforeEach
    void setUpClient() {
        client = RestTestClient.bindToServer()
                .baseUrl("http://127.0.0.1:" + port)
                .build();
    }

    /** 공통 응답에서 data를 지정한 타입으로 읽는다. */
    protected static <T> ParameterizedTypeReference<Body<T>> bodyOf(Class<T> type) {
        return ParameterizedTypeReference.forType(
                ResolvableType.forClassWithGenerics(Body.class, type).getType());
    }

    protected record Body<T>(boolean success, T data) {}
}
