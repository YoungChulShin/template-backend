# springboot-java 기술 스택과 구현 기준

공통 [도메인 요구사항](../../docs/domain.md)을 Java/Spring Boot로 구현할 때 적용하는 기준이다.

| 항목 | 결정 |
|---|---|
| 언어·런타임 | Java 25, 가상 스레드 사용 |
| 프레임워크 | Spring Boot 4.2.0 |
| Java 포맷 검사 | Spotless, Palantir Java Format |
| 아키텍처 테스트 | ArchUnit |
| 데이터 저장·접근 | MySQL, Spring Data JDBC, HikariCP |
| 캐시 | Spring Cache, Caffeine(서버 메모리), Redis(공용 저장소) |
| 주문 중복 방지 | Redis에 요청 키를 보관한다. |
| 아키텍처 | 마이크로서비스 아키텍처(MSA) |
| 서비스 간 통신 | HTTP/JSON 동기 호출에 Spring HTTP Service Client와 `RestClient`를 사용한다. |
| 외부 호출 제어 | 재시도와 동시 호출 제한은 Spring Framework(`@Retryable`, `@ConcurrencyLimit`), 서킷 브레이커는 Resilience4j를 사용한다. |
| 상태 확인 | Spring Boot Actuator |
| 요청 추적 | Micrometer Tracing, OpenTelemetry. 서비스 사이에는 W3C Trace Context(`traceparent`)로 전달한다. |
| 컨테이너 이미지 | Jib Gradle 플러그인, Eclipse Temurin JRE 25 |
| 로그 | SLF4J, Logback. 로컬이 아닌 환경에서는 logstash-logback-encoder로 JSON을 출력한다. |
| 개발용 API 문서화 | Spring MVC 컨트롤러와 DTO에서 springdoc-openapi로 OpenAPI 명세를 생성하고 Swagger UI로 제공한다. |
| 외부 API 문서화 | 생성된 OpenAPI 명세를 Redocly CLI로 빌드해 Redoc 2 정적 HTML로 제공한다. |

상품·주문 서비스의 회원 조회 URL은 `commerce.member-service.base-url`로 지정한다. 기본 주소는 `http://127.0.0.1:8080`이다. `spring.http.serviceclient.member` 설정에서 연결 타임아웃은 1초, 읽기 타임아웃은 3초로 지정한다. 동시 호출 수는 `commerce.member-service.concurrency-limit`, 서킷 브레이커 기준은 `resilience4j.circuitbreaker`에서 조정한다.

## 환경별 설정

DB와 Redis의 접속 정보는 `application.yml` 한 곳에 적고, 프로필별 파일이나 구역으로 나누지 않는다. 기본값은 Compose로 띄운 로컬 환경이다. 다른 환경에서는 `SPRING_DATASOURCE_WRITER_URL`, `SPRING_DATA_REDIS_HOST`처럼 Spring 설정 이름을 대문자와 밑줄로 바꾼 환경 변수로 덮어쓴다. 다른 환경의 계정이나 비밀번호는 저장소에 두지 않는다.

배포할 때 Redis 환경 변수를 빠뜨려도 서버는 시작되고, 로컬 주소에 연결하지 못했다는 `WARN` 로그만 남는다.

`local` 프로필은 로그를 읽기 쉬운 글자로 출력할 때만 쓴다.

## 로컬 Java 환경

공통 Gradle 루트의 [`.sdkmanrc`](../.sdkmanrc)는 로컬 개발용 Java 25 JDK를 지정한다. SDKMAN!이 설치된 환경에서 저장소 루트를 기준으로 다음 명령을 실행한다.

```sh
cd springboot-java
sdk env install
sdk env
```

지정된 JDK가 이미 설치되어 있으면 `sdk env`만 실행하면 된다. 각 서비스의 독립 빌드에도 같은 JDK와 Java 25 도구 체인을 사용한다.

## API 문서화

각 서비스는 `/v3/api-docs`로 JSON 명세를, `/v3/api-docs.yaml`로 YAML 명세를 제공한다. `/swagger-ui.html`에서 생성된 명세를 확인할 수 있다.

외부 공유용 문서는 서비스를 실행한 뒤 `generateApiDocs` Gradle 태스크로 생성한다. Node.js와 npm이 필요하다. 공통 Gradle 루트에서 아래와 같이 서비스를 지정하면 각 서비스의 `build/api-docs/index.html`에 저장된다.

```sh
./gradlew :member-service:bootstrap:bootstrap-api:generateApiDocs
./gradlew :commerce-service:bootstrap:bootstrap-api:generateApiDocs
```

기본 서버 주소는 회원 서비스가 `http://127.0.0.1:8080`, 상품·주문 서비스가 `http://127.0.0.1:18082`다. 다른 포트로 실행했다면 `-PapiDocsBaseUrl=http://127.0.0.1:18080`처럼 주소를 지정한다. 서비스 폴더에서 독립적으로 빌드할 때는 `./gradlew generateApiDocs`를 실행한다.

## 구현 기준

| 항목 | 기준 |
|---|---|
| 빌드·로컬 실행 | 각 서비스를 독립적으로 빌드하고, 로컬에서 MySQL을 사용해 전체 주문 흐름을 실행할 수 있어야 한다. |
| 테스트 | 도메인 규칙은 단위 테스트로 검증한다. 동시 재고 차감과 서비스 간 호출 실패 후 재시도는 통합 테스트로 검증한다. |
| DB 마이그레이션 | 서비스별 스키마 변경 이력을 버전 관리한다. 빈 DB 초기화와 기존 DB 업그레이드에 같은 이력을 사용한다. |
| 운영 관측 | 서비스별 상태, 오류율, 응답 시간을 확인하고 하나의 주문 요청을 서비스 간에 추적할 수 있어야 한다. |
| 구현 가이드 | 가상 스레드 환경에서 DB 커넥션 풀과 타임아웃을 다루는 방법, API 입력 검증·오류 응답·멱등성을 구현하고 테스트하는 방법을 실제 사례로 설명한다. |
