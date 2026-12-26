package com.example.commerce.adapter.out.http.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.commerce.application.domain.order.exception.OrderMemberLookupException;
import com.example.commerce.application.port.out.member.MemberClient;
import com.example.commerce.support.http.client.circuitbreaker.CircuitBreakerLoggingConfiguration;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.imperative.ImperativeHttpClientAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.service.HttpServiceClientPropertiesAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.service.HttpServiceClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.resilience.InvocationRejectedException;

@DisplayName("회원 서비스 호출 제어")
class MemberHttpResilienceTest {
    private static final String MEMBER = "{\"data\":{\"id\":42,\"phoneNumber\":\"01012345678\"}}";

    private final AtomicInteger requests = new AtomicInteger();
    private final ExecutorService serverExecutor = Executors.newVirtualThreadPerTaskExecutor();
    private volatile Responder responder = MemberHttpResilienceTest::respondMember;
    private HttpServer server;
    private ApplicationContextRunner contextRunner;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(serverExecutor);
        server.createContext("/", exchange -> {
            try (exchange) {
                responder.respond(exchange, requests.incrementAndGet());
            }
        });
        server.start();
        contextRunner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        MemberHttpConfiguration.class,
                        CircuitBreakerAutoConfiguration.class,
                        CircuitBreakerLoggingConfiguration.class,
                        HttpClientAutoConfiguration.class,
                        ImperativeHttpClientAutoConfiguration.class,
                        HttpServiceClientPropertiesAutoConfiguration.class,
                        JacksonAutoConfiguration.class,
                        RestClientAutoConfiguration.class,
                        HttpServiceClientAutoConfiguration.class))
                .withPropertyValues(
                        "spring.http.serviceclient.member.base-url=http://127.0.0.1:"
                                + server.getAddress().getPort(),
                        "spring.http.serviceclient.member.read-timeout=3s",
                        "commerce.member-service.concurrency-limit=2",
                        "resilience4j.circuitbreaker.configs.default.sliding-window-size=4",
                        "resilience4j.circuitbreaker.configs.default.minimum-number-of-calls=4",
                        "resilience4j.circuitbreaker.configs.default.failure-rate-threshold=50",
                        "resilience4j.circuitbreaker.configs.default.slow-call-rate-threshold=50",
                        "resilience4j.circuitbreaker.configs.default.slow-call-duration-threshold=2s",
                        "resilience4j.circuitbreaker.configs.default.wait-duration-in-open-state=300ms",
                        "resilience4j.circuitbreaker.configs.default.permitted-number-of-calls-in-half-open-state=1",
                        "resilience4j.circuitbreaker.configs.default.ignore-exceptions="
                                + InvocationRejectedException.class.getName(),
                        "resilience4j.circuitbreaker.instances.member.base-config=default");
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
        serverExecutor.shutdownNow();
    }

    @Test
    @DisplayName("일시적인 5xx는 한 번 더 호출해 성공한다")
    void retriesServerErrorOnce() {
        responder = (exchange, count) -> {
            if (count == 1) {
                exchange.sendResponseHeaders(503, -1);
            } else {
                respondMember(exchange, count);
            }
        };

        contextRunner.run(context -> {
            assertThat(context.getBean(MemberClient.class).find(42L)).isPresent();
            assertThat(requests).hasValue(2);
        });
    }

    @Test
    @DisplayName("응답이 제한 시간을 넘으면 한 번 더 호출해 성공한다")
    void retriesReadTimeoutOnce() {
        responder = (exchange, count) -> {
            if (count == 1) {
                sleep(1000);
            }
            respondMember(exchange, count);
        };

        contextRunner
                .withPropertyValues("spring.http.serviceclient.member.read-timeout=300ms")
                .run(context -> {
                    assertThat(context.getBean(MemberClient.class).find(42L)).isPresent();
                    assertThat(requests).hasValue(2);
                });
    }

    @Test
    @DisplayName("없는 회원은 재시도하지 않고, 반복해서 조회해도 호출을 막지 않는다")
    void treatsNotFoundAsSuccess() {
        responder = (exchange, count) -> respond(
                exchange,
                404,
                "{\"success\":false,\"data\":null,\"error\":{\"code\":\"MEMBER_NOT_FOUND\",\"message\":\"\"}}");

        contextRunner.run(context -> {
            var memberClient = context.getBean(MemberClient.class);

            for (var i = 0; i < 5; i++) {
                assertThat(memberClient.find(42L)).isEmpty();
            }

            assertThat(requests).hasValue(5);
            var circuitBreaker = circuitBreaker(context);
            assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
            assertThat(circuitBreaker.getMetrics().getNumberOfSuccessfulCalls()).isEqualTo(4);
        });
    }

    @Test
    @DisplayName("계속 실패하면 호출을 멈추고, 대기 시간이 지난 뒤 성공하면 다시 호출한다")
    void opensAfterFailuresAndRecovers() {
        responder = (exchange, count) -> exchange.sendResponseHeaders(503, -1);

        contextRunner.run(context -> {
            var memberClient = context.getBean(MemberClient.class);
            for (var i = 0; i < 4; i++) {
                assertLookupFails(memberClient);
            }
            assertThat(requests).hasValue(8);

            assertThatExceptionOfType(OrderMemberLookupException.class)
                    .isThrownBy(() -> memberClient.find(42L))
                    .withCauseInstanceOf(CallNotPermittedException.class);
            assertThat(requests).hasValue(8);

            responder = MemberHttpResilienceTest::respondMember;
            sleep(400);

            assertThat(memberClient.find(42L)).isPresent();
            assertThat(circuitBreaker(context).getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        });
    }

    @Test
    @DisplayName("성공하더라도 느린 응답이 반복되면 호출을 멈춘다")
    void opensAfterSlowCalls() {
        responder = (exchange, count) -> {
            sleep(150);
            respondMember(exchange, count);
        };

        contextRunner
                .withPropertyValues("resilience4j.circuitbreaker.configs.default.slow-call-duration-threshold=100ms")
                .run(context -> {
                    var memberClient = context.getBean(MemberClient.class);
                    for (var i = 0; i < 4; i++) {
                        assertThat(memberClient.find(42L)).isPresent();
                    }

                    assertLookupFails(memberClient);
                    assertThat(requests).hasValue(4);
                });
    }

    @Test
    @DisplayName("동시 호출 수를 넘은 요청은 기다리지 않고 실패하며 서킷 브레이커의 실패로 세지 않는다")
    void rejectsCallsOverConcurrencyLimit() {
        var arrived = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        responder = (exchange, count) -> {
            arrived.countDown();
            await(release);
            respondMember(exchange, count);
        };

        contextRunner.run(context -> {
            var memberClient = context.getBean(MemberClient.class);
            try (var callers = Executors.newVirtualThreadPerTaskExecutor()) {
                var first = callers.submit(() -> memberClient.find(42L));
                var second = callers.submit(() -> memberClient.find(42L));
                try {
                    await(arrived);
                    for (var i = 0; i < 5; i++) {
                        assertThatExceptionOfType(OrderMemberLookupException.class)
                                .isThrownBy(() -> memberClient.find(42L))
                                .withCauseInstanceOf(InvocationRejectedException.class);
                    }
                    assertThat(requests).hasValue(2);
                } finally {
                    release.countDown();
                }

                assertThat(first.get()).isPresent();
                assertThat(second.get()).isPresent();
            }

            var metrics = circuitBreaker(context).getMetrics();
            assertThat(metrics.getNumberOfFailedCalls()).isZero();
            assertThat(metrics.getNumberOfSuccessfulCalls()).isEqualTo(2);
            assertThat(memberClient.find(42L)).isPresent();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"error\":{\"code\":\"RESOURCE_NOT_FOUND\"}}", "{}", "<html>"})
    @DisplayName("없는 회원이라는 오류 코드가 없는 404는 조회 실패로 처리하고 서킷 브레이커의 실패로 센다")
    void treatsUnknownNotFoundAsFailure(String body) {
        responder = (exchange, count) -> respond(exchange, 404, body);

        contextRunner.run(context -> {
            assertLookupFails(context.getBean(MemberClient.class));

            assertThat(requests).hasValue(1);
            assertThat(circuitBreaker(context).getMetrics().getNumberOfFailedCalls())
                    .isEqualTo(1);
        });
    }

    @Test
    @DisplayName("본문을 조금씩 보내는 응답도 전체 제한 시간을 넘으면 실패한다")
    void limitsWholeResponseTime() {
        responder = (exchange, count) -> {
            var body = MEMBER.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            for (var value : body) {
                exchange.getResponseBody().write(value);
                exchange.getResponseBody().flush();
                sleep(50);
            }
        };

        contextRunner
                .withPropertyValues("spring.http.serviceclient.member.read-timeout=300ms")
                .run(context -> {
                    var startedAt = System.nanoTime();

                    assertLookupFails(context.getBean(MemberClient.class));

                    assertThat(Duration.ofNanos(System.nanoTime() - startedAt)).isLessThan(Duration.ofMillis(1500));
                });
    }

    @Test
    @DisplayName("재시도가 끝날 때까지 동시 호출 한 자리를 차지한다")
    void holdsPermitWhileRetrying() throws Exception {
        var failed = new CountDownLatch(1);
        responder = (exchange, count) -> {
            if (count == 1) {
                exchange.sendResponseHeaders(503, -1);
                failed.countDown();
            } else {
                respondMember(exchange, count);
            }
        };

        contextRunner
                .withPropertyValues("commerce.member-service.concurrency-limit=1")
                .run(context -> {
                    var memberClient = context.getBean(MemberClient.class);
                    try (var caller = Executors.newVirtualThreadPerTaskExecutor()) {
                        var retrying = caller.submit(() -> memberClient.find(42L));
                        await(failed);
                        sleep(30);

                        assertThatExceptionOfType(OrderMemberLookupException.class)
                                .isThrownBy(() -> memberClient.find(42L))
                                .withCauseInstanceOf(InvocationRejectedException.class);
                        assertThat(retrying.get()).isPresent();
                    }
                });
    }

    @Test
    @DisplayName("서킷 브레이커 설정에 회원 서비스가 없으면 서비스가 시작되지 않는다")
    void requiresCircuitBreakerInstance() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        MemberHttpConfiguration.class,
                        CircuitBreakerAutoConfiguration.class,
                        HttpClientAutoConfiguration.class,
                        ImperativeHttpClientAutoConfiguration.class,
                        HttpServiceClientPropertiesAutoConfiguration.class,
                        RestClientAutoConfiguration.class,
                        HttpServiceClientAutoConfiguration.class))
                .withPropertyValues(
                        "commerce.member-service.concurrency-limit=2",
                        "resilience4j.circuitbreaker.instances.other.sliding-window-size=4")
                .run(context -> assertThat(context)
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("resilience4j.circuitbreaker.instances.member"));
    }

    private static CircuitBreaker circuitBreaker(ApplicationContext context) {
        return context.getBean(CircuitBreakerRegistry.class).circuitBreaker("member");
    }

    private static void assertLookupFails(MemberClient memberClient) {
        assertThatExceptionOfType(OrderMemberLookupException.class).isThrownBy(() -> memberClient.find(42L));
    }

    private static void respondMember(HttpExchange exchange, int count) throws IOException {
        respond(exchange, 200, MEMBER);
    }

    private static void respond(HttpExchange exchange, int status, String json) throws IOException {
        var body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private interface Responder {
        void respond(HttpExchange exchange, int count) throws IOException;
    }
}
