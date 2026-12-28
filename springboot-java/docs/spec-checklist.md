# 스펙 체크리스트

[백엔드 기술 체크리스트](../../docs/backend.md)의 항목을 이 구현이 지켰는지 기록한다. 기능이나 테스트를 바꾸면 함께 고친다.

| 상태 | 뜻 |
|---|---|
| 완료 | 구현했고 자동화된 테스트로 확인한다 |
| 테스트 필요 | 구현했고 실행 중인 서버나 코드로 확인했지만, 자동화된 테스트가 없거나 일부만 확인한다 |
| 미완료 | 스펙을 지키지 못한다 |

## 남은 일

- **테스트 필요:** REQ-5, DATA-2, DATA-9, DATA-12, CACHE-4, ASYNC-2, OPS-1, OPS-2, OPS-3, OPS-4, ARCH-4, TEST-3

## 요청 처리

| ID | 상태 | 구현 | 확인 |
|---|---|---|---|
| REQ-1 동시 요청 제한 | 완료 | `RequestConcurrencyLimitFilter` | `RequestConcurrencyLimitIntegrationTest` |
| REQ-2 입력 검증 | 완료 | 요청 DTO의 Bean Validation, `ApiExceptionHandler` | API별 통합 테스트, `RequestFormatIntegrationTest` |
| REQ-3 오류 응답 | 완료 | `ApiExceptionHandler` | `OrderCancelIntegrationTest` |
| REQ-4 중복 주문 방지 | 완료 | `OrderModifyService`, `OrderIdempotencyRedisStore` | `OrderIdempotencyIntegrationTest`, `RedisOutageIntegrationTest` |
| REQ-5 연결이 끊긴 요청 | 테스트 필요 | 서블릿은 연결이 끊겨도 처리를 멈추지 않는다 | 주문하는 중에 연결을 끊어 주문, 재고, 알림이 처리되는 것을 확인했다 |
| REQ-6 큰 요청 거부 | 완료 | `RequestBodySizeLimit`, `PlaceOrderRequest` | `RequestFormatIntegrationTest`, `OrderIdempotencyIntegrationTest` |

## 외부 호출

| ID | 상태 | 구현 | 확인 |
|---|---|---|---|
| EXT-1 타임아웃 | 완료 | `spring.http.serviceclient.member` | `MemberHttpResilienceTest`. 연결 타임아웃은 설정만 하고 따로 테스트하지 않는다 |
| EXT-2 재시도 | 완료 | `MemberHttpApi`의 `@Retryable` | `MemberHttpResilienceTest` |
| EXT-3 동시 호출 제한 | 완료 | `MemberHttpApi`의 `@ConcurrencyLimit` | `MemberHttpResilienceTest` |
| EXT-4 서킷 브레이커 | 완료 | `resilience4j.circuitbreaker`, `CircuitBreakerLoggingConfiguration` | `MemberHttpResilienceTest` |
| EXT-5 실패 처리 | 완료 | `MemberHttpClient` | `MemberHttpClientTest`, `MemberHttpResilienceTest`, `OrderPlacerIntegrationTest` |
| EXT-6 호출 위치 | 완료 | `OrderModifyService`가 회원을 조회한 뒤 트랜잭션을 시작한다 | `OrderPlacerIntegrationTest` |

## 데이터

| ID | 상태 | 구현 | 확인 |
|---|---|---|---|
| DATA-1 저장소 | 완료 | `adapter-out-jdbc` | `MemberRepositoryTest`, `ProductRepositoryTest`, `OrderRepositoryTest` |
| DATA-2 마이그레이션 | 테스트 필요 | Flyway | 마이그레이션한 DB와 [DB 스키마](../../docs/database.md)의 테이블이 같은 것을 확인했다 |
| DATA-3 writer와 reader | 완료 | `RoutingDataSource` | `DataSourceConfigurationTest` |
| DATA-4 커넥션 풀 | 완료 | HikariCP | `DatabaseConnectionIntegrationTest` |
| DATA-5 제한 시간 | 완료 | `spring.transaction`, `spring.jdbc.template`, 드라이버 설정 | `DatabaseConnectionIntegrationTest`. 제한 시간이 지난 쿼리가 DB에 남지 않는 것은 직접 확인했다 |
| DATA-6 트랜잭션 범위 | 완료 | `OrderModifyService` | `OrderPlacerIntegrationTest`, `OrderCancelIntegrationTest` |
| DATA-7 주문 동시 변경 | 완료 | `OrderJdbcRepository.updateStatus`의 버전 조건 | `OrderRepositoryTest`, `OrderCancelIntegrationTest`, `OrderShipIntegrationTest` |
| DATA-8 재고 동시 변경 | 완료 | `ProductRepository.findByIdForUpdate`의 비관적 잠금. 교착은 `SERVICE_UNAVAILABLE`로 응답한다 | `StockConcurrencyIntegrationTest`, `OrderIdempotencyIntegrationTest` |
| DATA-9 목록 조회 | 테스트 필요 | 상품과 운영자 주문은 쿼리 한 번, 내 주문은 목록과 전체 건수 두 번 | 코드에서 확인했다 |
| DATA-10 생성·수정 시각 | 완료 | `BaseEntity`, `JdbcAuditingConfiguration`, `OrderJdbcRepository.updateStatus` | `MemberRepositoryTest`, `ProductRepositoryTest`, `OrderRepositoryTest` |
| DATA-11 삭제 | 완료 | `StatefulEntity`, `ProductJdbcAdapter`, `ProductRepository.findByIdForUpdateIncludingDeleted` | `ProductDeleteIntegrationTest`, `OrderPlacerIntegrationTest` |
| DATA-12 무중단 스키마 변경 | 테스트 필요 | `V10__add_products_entity_status.sql`부터 지킨다 | 리뷰에서 본다. 규칙을 정하기 전에 생성·수정 시각을 추가한 회원 V2, 상품·주문 V8과 V9는 지키지 않아, 적용하는 동안 이전 서버를 멈춰야 한다. 상품·주문 V11은 기존 주문항목을 한 번에 채우므로, 주문이 많은 DB에서는 적용하는 동안 주문이 늦어지거나 실패할 수 있다 |

## 캐시

| ID | 상태 | 구현 | 확인 |
|---|---|---|---|
| CACHE-1 서버 메모리 캐시 | 완료 | `adapter-out-cache-caffeine`, `MemberHttpClient` | `OrderPlacerIntegrationTest`, `CaffeineCacheConfigurationTest` |
| CACHE-2 공용 캐시 | 완료 | `ProductQueryService.findDetail`, `SharedCacheConfiguration` | `ProductCacheIntegrationTest` |
| CACHE-3 캐시 지우기 | 완료 | `ProductJdbcAdapter.update` | `ProductCacheIntegrationTest`, `RedisOutageIntegrationTest` |
| CACHE-4 판단에 쓰지 않기 | 테스트 필요 | 주문과 상품 변경은 `ProductRepository.findByIdForUpdate`를 쓴다 | 캐시에만 재고를 넣고 주문해 재고 부족으로 거부되는 것을 확인했다 |
| CACHE-5 Redis 장애 | 완료 | `FaultTolerantRedisCache` | `RedisOutageIntegrationTest` |

## 비동기 처리

| ID | 상태 | 구현 | 확인 |
|---|---|---|---|
| ASYNC-1 실행 시점 | 완료 | `OrderNotificationService` | `OrderPlacerIntegrationTest`, `OrderShipIntegrationTest` |
| ASYNC-2 동시 실행 제한 | 테스트 필요 | `AsyncConfiguration` | `AsyncConfigurationTest`는 상한 설정만 확인하고, 상한에 닿았을 때 기다리는지는 확인하지 않는다 |
| ASYNC-3 실패 처리 | 완료 | `OrderNotificationService` | `OrderShipIntegrationTest` |

## 추적과 로그

| ID | 상태 | 구현 | 확인 |
|---|---|---|---|
| OBS-1 요청 추적 | 완료 | `spring-boot-starter-opentelemetry`, `TraceIdHeaderFilter` | `OrderPlacerIntegrationTest`, `MemberRegistrationIntegrationTest` |
| OBS-2 로그 형식 | 완료 | `support-logging` | `OrderCancelIntegrationTest` |
| OBS-3 요청 로그 | 완료 | `HttpLoggingFilter` | `OrderCancelIntegrationTest`. 거절한 요청의 로그는 직접 확인했다 |
| OBS-4 개인정보 가리기 | 완료 | `LogBodyFormatter` | `MemberRegistrationIntegrationTest` |
| OBS-5 상태 확인 | 완료 | Spring Boot Actuator | `HealthCheckIntegrationTest`. reader만 끊겼을 때 전체 상태가 503인 것은 직접 확인했다 |

## 실행과 종료

| ID | 상태 | 구현 | 확인 |
|---|---|---|---|
| OPS-1 그레이스풀 셧다운 | 테스트 필요 | 요청은 Spring Boot의 기본 동작, 비동기 작업은 `spring.task.execution.shutdown` | 처리 중인 주문에 응답한 뒤 종료하고 새 연결은 받지 않는 것을 확인했다. 비동기 작업을 기다리는지는 확인하지 않았다 |
| OPS-2 환경별 설정 | 테스트 필요 | `application.yml` | 환경 변수로 동시 요청 제한을 0으로 바꾸면 시작에 실패하는 것을 확인했다 |
| OPS-3 독립 실행 | 테스트 필요 | 서비스별 Gradle 빌드와 `compose.yaml` | Redis가 없으면 시작하고 MySQL이 없으면 종료하는 것을 확인했다. reader 주소를 따로 두면 시작할 때 reader에도 연결할 수 있어야 한다 |
| OPS-4 컨테이너 | 테스트 필요 | Jib Gradle 플러그인, `compose.yaml` | 컨테이너로 띄워 시나리오를 통과하고, 처리 중에 멈춰도 응답을 끝까지 받는 것을 확인했다 |

## 구조와 테스트

| ID | 상태 | 구현 | 확인 |
|---|---|---|---|
| ARCH-1 도메인 분리 | 완료 | [아키텍처](architecture.md#애플리케이션-패키지) | `MemberArchitectureTest`, `CommerceArchitectureTest` |
| ARCH-2 포트와 어댑터 | 완료 | [포트 네이밍](architecture.md#포트-네이밍) | `MemberArchitectureTest`, `CommerceArchitectureTest` |
| ARCH-3 의존 방향 검사 | 완료 | ArchUnit. Gradle `check`에 포함된다 | `MemberArchitectureTest`, `CommerceArchitectureTest` |
| ARCH-4 API 문서 | 테스트 필요 | springdoc-openapi | 만들어진 문서와 API 명세를 비교하고 실제 응답 31건을 명세의 스키마로 검사했다. 자동으로 비교하지는 않는다 |
| TEST-1 통합 테스트 | 완료 | Testcontainers의 MySQL과 Redis, 테스트용 HTTP 서버 | [HTTP 통합 테스트](testing-conventions.md#http-통합-테스트) |
| TEST-2 공통 시나리오 | 완료 | [API 테스트](../../api-tests/README.md) | 두 서비스를 띄우고 시나리오를 실행했다 |
| TEST-3 부하 테스트 | 테스트 필요 | [부하 테스트](../../load-tests/README.md) | 짧게 시험해 실패 없이 끝나는 것을 확인했다. 기준이 될 결과는 아직 남기지 않았다 |
