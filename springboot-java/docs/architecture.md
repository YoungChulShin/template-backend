# 아키텍처

Java/Spring Boot 구현은 회원 서비스와 상품·주문 서비스로 나눈다. 두 서비스는 `springboot-java` Gradle 루트의 하위 프로젝트이며, 서비스별로 빌드하고 배포할 수 있다. 각 서비스 내부에는 헥사고날 아키텍처를 적용한다. 유스케이스와 용어는 [도메인 정의](../../docs/domain.md)와 [용어사전](../../docs/glossary.md)을 따르고, 실행 환경은 [기술 스택](tech-stack.md)을 따른다.

## 서비스 경계

| 서비스 | 소유하는 데이터 | 책임 |
|---|---|---|
| `member-service` | 회원 | 회원 가입·조회, 휴대폰 번호 중복 방지, 주문에 필요한 회원 정보 제공 |
| `commerce-service` | 상품, 주문, 주문항목 | 상품과 재고 관리, 주문 생성·조회·취소·발송·배송 완료, 알림 발송 요청 |

각 서비스는 자신의 MySQL 스키마와 마이그레이션을 소유한다. 주문은 회원을 식별자로 참조한다. 상품·주문 서비스의 `MemberClient.find`는 회원 서비스의 `GET /api/v1/members/{memberId}`를 통해 주문에 필요한 회원 ID와 휴대폰 번호를 조회한다. 서비스 사이의 요청·응답과 오류는 OpenAPI로 정의한다.

## Gradle 모듈

`springboot-java/settings.gradle.kts`에 두 서비스와 각 서비스의 Gradle 모듈을 등록한다. 서비스 디렉터리를 복사해 독립 빌드할 수 있도록 서비스별 Wrapper와 `settings.gradle.kts`도 둔다. 모듈을 추가할 때는 공통 루트와 해당 서비스의 설정에 모두 등록한다.

포트와 어댑터의 방향은 애플리케이션을 기준으로 이름을 짓는다. `in`은 외부가 애플리케이션을 호출하는 방향이고, `out`은 애플리케이션이 외부 기능을 호출하는 방향이다.

```text
springboot-java/
├── member-service/
│   ├── bootstrap/bootstrap-api/
│   ├── application/
│   ├── adapter-in/adapter-in-web-api/
│   ├── adapter-out/adapter-out-jdbc/
│   └── support/support-logging/
└── commerce-service/
    ├── bootstrap/bootstrap-api/
    ├── application/
    ├── adapter-in/adapter-in-web-api/
    ├── adapter-out/
    │   ├── adapter-out-cache-caffeine/       # 서버 메모리 캐시
    │   ├── adapter-out-jdbc/
    │   ├── adapter-out-msa-http/             # 회원 서비스 조회
    │   ├── adapter-out-notification-dummy/   # 알림톡·문자 더미 발송
    │   └── adapter-out-redis/                # 공용 캐시, 주문 요청 키
    └── support/
        ├── support-http-client/              # 외부 HTTP 호출 공통 코드(서킷 브레이커 상태 로그)
        └── support-logging/                  # 로그 형식
```

- `application`은 도메인 모델, 유스케이스 구현, 포트 인터페이스를 소유한다. 도메인 값 검증에는 Spring Core의 `Assert` 같은 유틸리티를 사용할 수 있다. 서비스에서 트랜잭션 경계를 선언한다.
- `adapter-in-web-api`는 HTTP 입력을 유스케이스의 입력 모델로 변환하고 진입 포트를 호출한다. `MemberController`는 `adapter.in.web.api.member`에 두고 요청·응답 모델은 하위 `dto` 패키지에 둔다. 내부 조회 API는 `adapter.in.web.api.internal`에 둔다.
- `adapter-out-*`은 외부 연동 포트를 구현한다. 영속성 어댑터는 Spring Data JDBC로 도메인 모델을 직접 저장하고, 리포지토리 위임, 저장 전 컬럼 범위 검증, 저장 후 재조회, 페이징 타입 변환, DB 오류의 도메인 예외 변환을 맡는다. `Money`, `PhoneNumber`, `Instant`처럼 컬럼 값과 모양이 다른 값은 어댑터의 변환기로 매핑한다. 어댑터는 `application`에 의존하며, 어댑터 간 직접 참조는 금지한다.
- `bootstrap-api`는 실행점이다. `application`은 컴파일 의존성으로, 선택한 어댑터는 `runtimeOnly`로 포함한다. 실행점에서 애플리케이션 서비스의 빈 등록 범위를 명시하고, 각 어댑터는 Spring Boot 자동 구성으로 자신의 빈을 등록한다. JDBC 리포지토리의 스캔 범위와 변환기 등록은 영속성 어댑터가 지정한다. 변환기는 서비스마다 `adapter.out.jdbc.support.conversion.JdbcConversionsConfiguration` 한 곳에서 등록하고, 리포지토리와 포트 구현체는 도메인별 설정(`MemberJdbcConfiguration` 등)에서 등록한다.
- `support-*`는 업무와 관계없이 여러 실행점이나 어댑터가 함께 쓰는 설정을 담는다. 외부 HTTP 호출에 함께 쓰는 코드는 `support-http-client`에 `circuitbreaker`처럼 용도별 패키지로 나눈다. 서비스를 독립적으로 빌드하도록 두 서비스가 모듈을 공유하지 않고 각자 둔다.

## 애플리케이션 패키지

각 서비스에는 `application` 모듈을 하나 둔다. 그 안에서는 계층을 먼저 나누고, 각 계층 안에서 도메인별로 구분한다. 다음은 상품·주문 서비스의 대표 패키지와 클래스다.

한 서비스의 여러 도메인에서 공유하는 모델은 `application.domain.shared`에 둔다. 상품·주문 서비스의 금액 타입 `Money`가 여기에 해당한다. 엔티티의 공통 부모 `BaseEntity`와 삭제할 수 있는 엔티티의 부모 `StatefulEntity`는 `application.domain` 바로 아래에 둔다.

```text
{base}.commerce.application
├── domain/                    BaseEntity, StatefulEntity, EntityStatus
│   ├── shared/                Money
│   ├── product/               Product, SaleStatus
│   └── order/                 Order, OrderItem, OrderStatus, PlaceOrderCommand
├── service/
│   ├── product/               AdminProductModifyService, ProductQueryService
│   └── order/                 OrderModifyService, AdminOrderModifyService, OrderNotificationService
├── support/
│   ├── async/                 AsyncConfiguration
│   ├── cache/                 CacheConfiguration, CacheManagers, CacheNames
│   ├── error/                 ErrorCode
│   ├── page/                  OffsetLimit, Page, Slice
│   └── transaction/           TransactionRunner
└── port/
    ├── in/
    │   ├── product/           AdminProductManager
    │   └── order/             OrderPlacer, OrderPlacementCommand, AdminOrderManager
    └── out/
        ├── product/           ProductRepository
        ├── order/             OrderRepository, OrderIdempotencyStore
        ├── member/            MemberClient, Member
        └── notification/      OrderNotificationSender
```

회원 서비스도 같은 규칙으로 `{base}.member.application` 아래에 `domain.member`, `service.member`, `port.in.member`, `port.out.member`, `support.error`를 둔다. 각 어댑터는 `adapter.in.web`, `adapter.out.jdbc`처럼 방향과 기술로 패키지를 구분한다. Web API 어댑터는 `order`, `product`처럼 도메인별 패키지에 컨트롤러와 DTO를 두고, 여러 컨트롤러가 함께 쓰는 코드는 `support` 아래에 `auth`(요청 사용자), `concurrency`(동시 처리 제한), `error`(오류 응답), `logging`(요청 로그), `response`(공통 응답), `trace`(추적 헤더)처럼 용도별로 둔다. 영속성 어댑터도 `order`, `product`처럼 도메인별로 나누고, 모듈 전체에 적용하는 설정은 `config` 아래에 `auditing`(생성·수정 시각), `datasource`(DB 연결)처럼, 여러 도메인이 함께 쓰는 코드는 `support` 아래에 `conversion`(값 변환)처럼 용도별로 둔다. HTTP DTO는 해당 어댑터가 소유한다. 영속성 매핑은 도메인 클래스에 Spring Data 매핑 애너테이션(`@Table`, `@Id`, `@MappedCollection` 등)으로 선언한다.

`application` 바로 아래의 패키지는 다음 네 가지다.

- `domain`: 도메인 모델과 업무 규칙, 도메인 예외
- `port`: 진입 포트(`in`)와 외부 연동 포트(`out`)
- `service`: 진입 포트를 구현하는 유스케이스
- `support`: 오류 코드, 페이징, 캐시, 비동기·트랜잭션 실행처럼 `application`에서 함께 쓰는 공통 코드. `async`, `cache`, `error`, `page`, `transaction`처럼 용도별 패키지로 나눈다.

ArchUnit으로 다음 의존성 경계를 검증한다.

- 도메인은 도메인 자체와 `support.error`의 `ErrorCode`에 의존할 수 있다. 포트는 도메인, 포트, 공통 페이징 타입에 의존할 수 있다. 두 계층에서 Java 표준 라이브러리, Lombok, Spring Core의 `org.springframework.util`을 공통 도구로 허용한다. 도메인에는 매핑 메타데이터인 `org.springframework.data.annotation`과 `org.springframework.data.relational.core.mapping`, 다른 애그리거트 참조 타입인 Spring Data JDBC의 `AggregateReference`만 추가로 허용하며, Spring Data 리포지토리·페이징 API와 JDBC 접근 API는 허용하지 않는다. 상품·주문 서비스의 `application` 모듈은 `AggregateReference` 때문에 `spring-data-jdbc`에 의존하므로, 그 밖의 JDBC 타입 사용은 ArchUnit이 막는다.
- `application` 바로 아래에는 `domain`, `port`, `service`, `support` 패키지만 둔다.
- 애플리케이션은 어댑터와 실행점에 의존하지 않는다.
- 어댑터는 애플리케이션 서비스 구현체, 실행점, 다른 어댑터를 직접 참조하지 않는다.
- 진입 어댑터는 외부 연동 포트를 직접 참조하지 않는다. 예를 들어 회원 가입 컨트롤러는 `MemberRegister`를 호출하고, 저장 포트인 `MemberRepository`는 유스케이스에서 호출한다.
- 상품·주문 서비스에서는 도메인 패키지 간 순환 의존성을 금지하고, 공유 모델이 개별 도메인 패키지에 의존하지 않도록 한다.

공통 페이징 타입은 `application.support.page`에 둔다. `OffsetLimit`은 건너뛸 행 수와 최대 조회 건수를 담는다. 전체 건수를 포함하는 조회 결과는 `Page<T>`, 항목과 다음 묶음의 존재 여부를 제공하는 결과는 `Slice<T>`로 표현한다. Spring Data의 페이징 타입은 영속성 어댑터에서 변환한다.

업무 규칙 위반과 유스케이스가 클라이언트에 알려야 하는 실패를 나타내는 예외는 해당 도메인의 `exception` 패키지에 둔다. 예를 들어 회원 등록 서비스는 이미 가입된 휴대폰 번호를 발견하면 `domain.member.exception.DuplicatePhoneNumberException`을 던진다. 영속성 어댑터도 휴대폰 번호 유일 제약 위반을 같은 예외로 변환한다. 회원 서비스 조회에 실패하면 HTTP 어댑터가 `domain.order.exception.OrderMemberLookupException`을 던진다.

서비스별 `application.support.error.ErrorCode` enum에 클라이언트가 사용하는 오류 코드 문자열과 한글 메시지를 정의한다. Web API의 공통 `@RestControllerAdvice`가 도메인 예외를 받아 `ErrorStatus`에서 오류 코드의 HTTP 상태를 정하고 [공통 응답](#공통-응답)의 `error`에 코드와 메시지를 담아 반환한다.

따로 처리하지 않은 예외도 `ApiExceptionHandler.handleException`이 같은 형식으로 응답한다.

- 없는 주소, 지원하지 않는 메서드처럼 Spring MVC가 거절한 요청은 원래의 4xx 상태와 헤더를 유지하고 공통 오류 코드를 담는다.
- 그 밖의 예외는 `500 INTERNAL_ERROR`로 응답한다. 응답에는 예외 메시지를 담지 않고, 예외 전체를 trace ID와 함께 `ERROR` 로그로 남긴다.
- 클라이언트가 구분해 처리해야 하는 오류는 이 공통 처리에 맡기지 않고 도메인 예외와 오류 코드를 정의한다.
- 필터에서 발생한 예외는 컨트롤러 밖이어서 이 처리를 거치지 않고 Spring Boot 기본 형식으로 응답한다.

### 공통 응답

모든 API는 성공과 실패를 같은 모양의 `ApiResponse`로 응답한다. 진입 어댑터의 `support.response`에 두며, 서비스는 이 타입을 알지 못한다.

| 필드 | 성공 | 실패 |
|---|---|---|
| `success` | `true` | `false` |
| `data` | 결과. 돌려줄 값이 없으면 `null` | `null` |
| `error` | `null` | `code`와 `message` |

- 실패도 HTTP 상태로 구분한다. 재고 부족이나 없는 상품처럼 예상한 실패는 4xx, 버그나 장애는 5xx로 응답하고 `200`으로 응답하지 않는다. 회원 서비스 장애처럼 다른 서비스 때문에 처리하지 못한 요청도 5xx다.
- 돌려줄 값이 없는 변경 API도 `204` 대신 `200`과 `ApiResponse.ok()`를 반환한다.
- `error.message`는 `ErrorCode`에 정의한, 사용자에게 보여 줄 수 있는 문장이다. 개발자가 볼 상세 내용은 응답에 담지 않고 로그에 남긴다.
- 전체 건수가 있는 목록은 `PageResponse`, 다음 항목의 존재 여부만 있는 목록은 `SliceResponse`를 `data`에 담는다. 페이지 번호나 전체 건수를 보여 줘야 하는 화면은 내 주문 목록처럼 `Page`로, 더 보기나 무한 스크롤 화면은 상품 목록처럼 `Slice`로 조회한다. `Slice`는 전체 건수를 세는 쿼리를 실행하지 않는다.
- `Slice` 목록은 페이지 번호 대신 마지막으로 받은 항목의 ID를 받아 그다음부터 조회한다(예: `lastProductId`). 뒤쪽 목록도 앞의 항목을 건너뛰며 읽지 않고, 조회하는 사이 목록이 바뀌어도 항목이 빠지거나 겹치지 않는다. 정렬 기준은 값이 겹치지 않아야 하므로, ID가 아닌 값으로 정렬하면 ID를 함께 조건에 넣는다.
- 상태 확인 API(`/actuator/health`)는 Spring Boot 형식을 그대로 쓴다.

## 포트 네이밍

### 진입 포트 (Provider)

진입 포트는 `application.port.in`에 둔다. 인터페이스 이름은 호출자가 쓸 역할을 드러내는 명사형으로 짓는다. 이름이 분명한 역할 하나는 `MemberRegister`, `MemberFinder`, `OrderPlacer`처럼 표현한다.

같은 역할에서 함께 사용하는 유스케이스는 한 포트에 둘 수 있다. 운영자의 기능은 도메인마다 `Admin{Domain}Controller`, `Admin{Domain}Manager`, `Admin{Domain}ModifyService` 하나씩에 모은다. `AdminProductManager`는 상품 등록, 정보 수정, 판매 중지와 재개, 삭제를 제공하고, `AdminOrderManager`는 모든 회원의 주문 조회, 발송, 배송 완료를 제공한다. 상품의 목록과 상세 조회는 고객과 운영자가 함께 `ProductFinder`를 쓴다. 회원의 주문 조회 포트인 `OrderFinder`에는 요청한 회원을 받지 않는 메서드를 두지 않아, 고객용 API가 다른 회원의 주문을 읽지 못하게 한다. 주문과 취소에 따른 재고 변경은 각 주문 유스케이스에서 처리한다.

메서드 이름은 용어사전의 도메인 동사를 사용한다. 상품 등록은 `AdminProductManager.register(command)`, 상품 정보 수정은 `AdminProductManager.updateInfo(productId, command)`, 주문하기는 `OrderPlacer.place(user, command)`, 주문 상세 조회는 `OrderFinder.find(user, orderId)`로 표현한다.

Web API 어댑터가 요청 값을 `PhoneNumber` 같은 도메인 타입으로 변환한다. 서비스와 도메인이 같은 명령을 사용하면 `RegisterMemberCommand`처럼 명령을 도메인 패키지에 두고 그대로 전달한다.

상품의 단건 조회와 미존재 처리는 `ProductFinder`에 둔다. 상품을 수정할 때는 같은 쓰기 트랜잭션 안에서 `find`로 조회하고 변경한 `Product`를 `ProductRepository.update`에 전달한다. 주문을 취소할 때는 `OrderFinder.find(user, orderId)`로 본인의 주문만 조회하고, 운영자의 처리는 `AdminOrderManager.find(orderId)`로 조회한다.

등록 포트는 저장된 도메인 객체를 반환한다. HTTP 응답에 공개할 필드는 컨트롤러의 응답 모델에서 선택한다.

### 외부 연동 포트

외부 연동 포트는 `application.port.out`에 둔다. 인터페이스 이름은 연동 역할을 나타내는 명사형으로 짓는다. 예를 들어 주문 저장과 조회는 `OrderRepository.save(order)`, `OrderRepository.findById(id)`로 표현한다.

저장소의 단순 조회는 애플리케이션 서비스가 `Repository` 포트를 직접 호출한다. 다른 서비스의 API를 호출하는 포트에는 `MemberClient`처럼 `Client`를 붙인다. 조회 결과가 없을 때의 처리가 유스케이스마다 달라지면 조회 포트는 `Optional`을 반환하고, 호출한 서비스가 처리한다. 조회와 공통 미존재 처리를 한 계약으로 제공할 때는 `Finder`에 둔다.

외부 연동 포트 전용 요청·응답 모델은 포트와 같은 패키지에 둔다. 예를 들어 `MemberClient`가 반환하는 회원 조회 모델 `Member`는 `application.port.out.member`에 둔다.

서비스 간 HTTP 메서드와 경로는 외부 연동 어댑터의 HTTP Service 인터페이스에 `@GetExchange` 등의 어노테이션으로 선언한다. 어댑터 구현체는 HTTP 응답을 검증하고 포트 모델과 애플리케이션 오류로 변환한다.

## 애플리케이션 서비스 네이밍

서비스 구현체는 도메인 이름으로 시작하고, 담당하는 업무를 그 뒤에 붙인다.

| 이름 형식 | 책임 | 예시 |
|---|---|---|
| `{Domain}QueryService` | 상세·목록 등 일반 조회 | `MemberQueryService`, `ProductQueryService` |
| `{Domain}ModifyService` | 등록·정보 수정·상태 변경 등 일반 변경 | `MemberModifyService`, `AdminProductModifyService`, `OrderModifyService` |
| `{Domain}{UseCase}Service` | 독립적인 책임을 가진 기능 | `OrderNotificationService` |

## 커밋 후 비동기 처리

알림처럼 결과가 응답에 영향을 주지 않는 부가 작업은 `@TransactionalEventListener`로 커밋된 뒤에 받고, `@Async`로 별도 스레드에서 실행한다. `@Async`는 클래스가 아니라 비동기로 실행할 메서드마다 붙인다. 롤백되면 실행하지 않으며, 응답은 작업을 기다리지 않는다.

- 가상 스레드를 사용하므로 스레드 풀을 만들지 않는다. 대신 외부 서비스에 요청이 한꺼번에 몰리지 않도록 실행기마다 동시 실행 수를 제한한다. 상한에 닿으면 작업을 맡기는 요청이 자리가 날 때까지 기다린다.
- 실행기는 `application.support.async.AsyncConfiguration`에 보호할 대상별로 등록하고, `@Async(AsyncConfiguration.NOTIFICATION_EXECUTOR)`처럼 상수로 이름을 지정한다. 같은 외부 서비스를 호출하는 작업은 한 실행기를 함께 쓴다. 상한은 `commerce.async.{개념}.concurrency-limit` 설정으로 조정한다.
- 이름을 지정하지 않은 작업은 기본 실행기에서 실행된다. 직접 등록한 실행기가 있어도 기본 실행기를 만들도록 `spring.task.execution.mode`를 `force`로 두고, `spring.task.execution.simple.concurrency-limit`으로 상한을 정한다.
- 비동기 작업의 예외는 호출한 쪽에 전달되지 않으므로 작업 안에서 처리하고 로그를 남긴다.
- 종료할 때는 `spring.task.execution.shutdown` 설정에 따라 진행 중인 작업을 기다린다. 서버가 비정상 종료되면 아직 끝나지 않은 작업은 유실된다. 유실되면 안 되는 작업은 보낼 내용을 같은 트랜잭션에서 DB에 저장하는 방식(아웃박스)을 검토한다.

## 트래픽 제어

진입 어댑터의 `RequestConcurrencyLimitFilter`가 서버 한 대가 동시에 처리하는 `/api/` 요청 수를 제한한다. 가상 스레드를 쓰면 톰캣의 스레드 수 설정이 적용되지 않아, 제한하지 않으면 DB 연결을 기다리는 요청이 계속 쌓인다.

- 상한은 `{서비스}.http.concurrency-limit`으로 정한다. DB와 외부 서비스는 커넥션 풀과 `@ConcurrencyLimit`이 따로 보호하므로, 이 값은 서버를 지키는 마지막 안전장치로 넉넉하게 둔다. DB와 CPU에 여유가 있는데 거절이 나오면 올린다.
- 넘친 요청은 기다리지 않고 `503 SERVICE_UNAVAILABLE`로 거절한다. 특정 사용자가 많이 보낸 것이 아니라 서버가 바쁜 것이므로 `429`를 쓰지 않는다.
- 요청 본문은 `{서비스}.http.max-request-body-size`까지 받는다. `RequestBodySizeLimit`이 본문을 읽으면서 세고, 넘으면 `413`으로 거부한다.
- 상태 확인 주소는 제한하지 않는다. 바쁜 서버를 멈춘 서버로 판단하면 안 된다.
- 필터는 추적 헤더, 요청 로그, 동시 처리 제한 순서로 실행한다. 거절한 요청도 로그와 `Trace-Id`로 확인할 수 있다.
- 사용자별 요청 횟수 제한은 서비스에 두지 않고 앞단의 API 게이트웨이에서 처리한다.

## 외부 호출 제어

다른 서비스가 느려지거나 멈춰도 우리 요청이 쌓이지 않도록 외부 연동 어댑터에서 호출을 제어한다. 회원 조회는 캐시, 서킷 브레이커, 동시 호출 제한과 재시도, HTTP 호출 순서로 거친다.

재시도와 동시 호출 제한처럼 Spring이 제공하는 기능은 Spring 것을 쓰고, 서킷 브레이커처럼 없는 것만 Resilience4j를 쓴다. Resilience4j의 `@Retry`, `@Bulkhead`는 쓰지 않는다.

- 타임아웃: 연결과 읽기 타임아웃을 서비스마다 반드시 지정한다.
- 재시도: HTTP Service 인터페이스의 메서드에 `@Retryable`을 붙인다. 연결 실패, 시간 초과, 5xx만 한 번 더 호출한다. 값을 바꾸는 호출은 두 번 처리될 수 있으므로, 상대 서비스가 중복 요청을 막아 줄 때만 재시도한다.
- 동시 호출 제한: 같은 메서드에 `@ConcurrencyLimit`을 붙이고 `policy`를 `REJECT`로 지정한다. 기본값은 자리가 날 때까지 기다려 요청이 쌓인다. 제한은 서버 한 대 기준이며, 애너테이션을 붙인 메서드마다 따로 센다.
- 서킷 브레이커: 서비스마다 하나씩 두고, 어댑터 구현체에서 HTTP Service 호출만 감싼다. 재시도까지 끝난 결과를 한 번으로 센다. 느린 응답도 실패처럼 다룬다. 상태는 서버마다 따로 가지며, 바뀌면 `support-http-client` 모듈이 `WARN` 로그를 남긴다.
- 없는 회원처럼 상대 서비스가 정상으로 판단한 404는 어댑터가 오류 코드(`MEMBER_NOT_FOUND`)를 확인해 정상 결과로 바꾸므로 성공으로 센다. 주소가 잘못돼 받은 404는 실패로 센다. 동시 호출 제한에 걸린 요청은 상대 서비스에 보내지 않았으므로 세지 않는다.
- 외부 서비스를 추가하면 `resilience4j.circuitbreaker.instances`에 이름을 등록하고 공통 기준인 `default`를 `base-config`로 지정한다. 다른 값만 덮어쓴다. 어댑터는 이름을 상수로 두고 `CircuitBreakerRegistry.find`로 찾아, 설정에 없으면 서비스가 시작되지 않게 한다.
- 호출하지 못한 경우도 어댑터가 `OrderMemberLookupException` 같은 도메인 예외로 바꾼다. 이전 값이나 빈 값으로 대신 응답하지 않는다.

## 캐시

Spring의 캐시 애너테이션(`@Cacheable`, `@CacheEvict`)을 사용한다. `application.support.cache`에서 저장 위치는 `CacheManagers`, 캐시 이름은 `CacheNames`에 상수로 두고, 저장 방식은 캐시 어댑터가 구현한다. 캐시를 쓰는 코드는 Caffeine이나 Redis를 알지 못한다.

| 저장 위치 | 구현 | 쓰는 곳 |
|---|---|---|
| `LOCAL` | `adapter-out-cache-caffeine`. 서버마다 메모리에 따로 저장한다 | 바뀐 것을 알 수 없어 보관 시간으로만 갱신하는 데이터. 예: 주문과 알림에서 조회하는 회원 |
| `SHARED` | `adapter-out-redis`의 `cache` 패키지. 모든 서버가 함께 쓰는 Redis에 저장한다 | 바뀌면 모든 서버에서 바로 지워야 하는 데이터. 예: 상품 상세 조회 |

- 캐시는 애너테이션을 기본으로 쓴다. 직접 저장하거나 지워야 하는 기능이 생기면 데이터별 포트를 `port.out`의 해당 도메인 아래에 만들고 Redis 어댑터가 구현한다. 포트 이름은 `OrderIdempotencyStore`처럼 캐시나 Redis가 아니라 업무에서 필요한 역할로 짓는다. `Object`를 받는 공통 포트는 만들지 않는다.
- 애너테이션에는 `cacheManager`와 `cacheNames`를 모두 지정한다. 기본 캐시를 두지 않으므로 `cacheManager`를 빠뜨리면 호출할 때 오류가 난다.
- 캐시한 값으로 쓰기를 판단하지 않는다. 화면용 조회는 `ProductFinder.findDetail`처럼 조회 모델을 반환하는 메서드로 나누고, 주문과 상품 변경은 항상 DB에서 읽는 `ProductRepository.findByIdForUpdate`를 쓴다.
- `Member`, `ProductDetail` 같은 불변 `record`만 저장한다. 메모리 캐시는 저장한 객체를 그대로 돌려주므로, 변경할 수 있는 애그리거트를 저장하면 한 요청의 변경이 다른 요청에 보인다.
- 조회 결과가 없으면 캐시하지 않는다. 없는 회원을 캐시하면 방금 가입한 회원이 주문하지 못할 수 있다. 예외도 캐시되지 않는다.
- 같은 객체 안에서 부른 메서드에는 캐시가 적용되지 않는다.

### 서버 메모리 캐시

- 다른 서비스가 소유한 데이터는 바뀌어도 알 수 없으므로 보관 시간을 짧게 두어 갱신한다. 회원의 휴대폰 번호가 바뀌면 최대 1분 동안 이전 번호로 알림을 보낼 수 있다.
- 다른 서비스 조회는 외부 연동 어댑터의 메서드에서 캐시한다. 예를 들어 `MemberHttpClient.find`에 붙이면 주문과 알림이 같은 캐시를 쓴다.
- 캐시를 추가할 때는 `CacheNames`에 이름을 추가하고 `commerce.cache.local.{이름}`에 보관 시간(`ttl`)과 최대 개수(`max-size`)를 설정한다.

### 공용 캐시

- 캐시는 저장 포트의 변경 메서드에서 지운다. 상품을 바꾸는 유스케이스가 모두 `ProductRepository.update`로 저장하므로, 유스케이스가 늘어도 지우는 것을 빠뜨리지 않는다. 저장 포트를 거치지 않고 SQL로 상품을 바꾸면 보관 시간이 지나야 반영된다.
- 변경이 커밋된 뒤에 지우고, 롤백되면 지우지 않는다. 커밋 전에 지우면 다른 요청이 이전 값을 다시 저장할 수 있다.
- 조회와 변경이 겹치거나 지우기에 실패하면 이전 값이 남을 수 있다. 이 시간을 제한하도록 보관 시간을 반드시 둔다.
- Redis에 연결할 수 없거나 값을 해석할 수 없으면 `WARN` 로그를 남기고 DB에서 읽는다. 그래서 Redis는 `/actuator/health`에 넣지 않는다. 명령마다 응답을 0.3초까지만 기다리므로, Redis가 응답하지 않으면 상품 상세 조회는 읽기와 저장을 합쳐 최대 0.6초쯤 느려진다.
- 값은 JSON으로, 키는 `commerce:cache:{이름}:{ID}`로 저장한다.
- 캐시를 추가할 때는 `CacheNames`에 이름을 추가하고 `SharedCacheConfiguration`에 저장할 타입을 등록한 뒤, `commerce.cache.shared.{이름}.ttl`을 설정한다. 등록했는데 설정이 없으면 서비스가 시작되지 않는다.

`adapter-out-redis`는 Redis를 쓰는 용도별로 패키지를 나눈다. 여러 패키지가 함께 쓰는 설정이 생기면 `config` 패키지에 둔다.

- `cache`: 사라져도 원본에서 다시 만들 수 있는 값. 오류를 무시하고 DB에서 읽는다.
- `storage`: 사라지면 동작이 달라지는 값. 외부 연동 포트를 구현하며 `storage.order`처럼 도메인별로 나눈다. 주문 요청 키처럼 확인하지 못하면 처리를 멈춘다.
- `lock`: 잠금이 필요해지면 추가한다. 얻지 못하면 처리를 멈춘다.

운영에서 Redis가 메모리가 찼을 때 오래된 값을 지우도록 설정하면 `storage`의 값도 지워질 수 있으므로, 캐시용 서버와 나누거나 지우지 않도록 설정한다.

## 요청 추적

요청마다 trace ID를 부여하고, 서비스 사이의 호출과 비동기 작업까지 같은 ID를 이어 준다. Spring Boot의 `spring-boot-starter-opentelemetry`를 사용하며, 추적 코드를 직접 작성하지 않는다.

- 요청에 W3C `traceparent` 헤더가 있으면 그 trace ID를 이어받고, 없으면 새로 만든다. 요청을 처리하는 로그에 trace ID가 함께 찍힌다.
- 다른 서비스는 Spring Boot가 구성한 HTTP Service Client로 호출한다. `RestClient.create()`처럼 직접 만든 클라이언트는 `traceparent`를 보내지 않아 추적이 끊긴다.
- 비동기 작업에는 `spring.task.execution.propagate-context` 설정으로 trace ID를 이어 준다. 실행기는 `SimpleAsyncTaskExecutorBuilder`로 만든다. 직접 생성한 실행기나 스레드에는 이 설정이 적용되지 않는다.
- 스케줄 작업은 `@Scheduled`로 실행한다. 실행할 때마다 새 trace ID가 시작되고, 그 안의 로그와 비동기 작업이 같은 ID를 갖는다. 여러 건을 처리하는 작업은 건마다 구분할 수 있도록 로그에 주문 ID 같은 업무 ID를 함께 남긴다.
- 실행 후 종료하는 배치처럼 추적이 자동으로 시작되지 않는 진입점은 작업을 감싸 추적을 직접 시작한다.
- 실행점을 추가할 때는 `spring-boot-starter-opentelemetry` 의존성과 `spring.application.name`을 넣고, 비동기 작업이 있으면 `propagate-context` 설정도 함께 넣는다.
- 진입 어댑터의 `TraceIdHeaderFilter`가 성공과 오류 응답 모두에 `Trace-Id` 헤더를 담는다.
- 추적 정보를 수집 서버로 보내지는 않는다. 수집 서버를 두면 `management.opentelemetry.tracing.export.otlp.endpoint`에 주소를 설정한다. 기본 표본 비율은 10%이며, 수집하지 않는 요청의 로그에도 trace ID는 찍힌다.

## 로그

로그 형식은 서비스마다 `support-logging` 모듈의 `logback-spring.xml`에서 관리한다. `local` 프로필에서는 읽기 쉬운 글자로, 그 밖의 환경에서는 `logstash-logback-encoder`로 한 줄에 JSON 하나씩 출력한다. JSON에는 서비스 이름(`service`)과 추적 번호(`trace_id`, `span_id`)가 들어간다.

- 검색하거나 집계할 값은 메시지에 이어 붙이지 않고 SLF4J의 `addKeyValue`로 넘긴다. JSON에서 각각의 필드가 된다. `logback-spring.xml`에 따로 등록하지 않아도 된다. 필드 이름은 `elapsed_ms`처럼 소문자와 밑줄로 쓴다.
- Java 코드는 SLF4J만 사용하고 `logstash-logback-encoder`의 API를 직접 부르지 않는다.
- 실행점은 `support-logging`을 `runtimeOnly`로 포함한다.

### 요청 로그

진입 어댑터의 `HttpLoggingFilter`가 `/api/`로 시작하는 요청마다 요청 로그와 응답 로그를 하나씩 남긴다. 두 로그는 `trace_id`로 잇는다. 요청 로그만 있고 응답 로그가 없으면 처리를 끝내지 못한 요청이다.

| 로그 | 필드 |
|---|---|
| 요청 | `http_method`, `url_path`, `url_pattern`, `user_id`(사용자 헤더가 있을 때), `request_body` |
| 응답 | `http_method`, `url_path`, `url_pattern`, `user_id`, `http_status`, `elapsed_ms`, `response_body` |

- API별로 집계할 때는 ID가 섞이지 않은 `url_pattern`(예: `/api/v1/orders/{orderId}`)을 사용한다. 처리할 컨트롤러가 없는 요청에는 이 필드가 없다.
- 응답 로그는 5xx면 `ERROR`, 그 밖에는 `INFO`로 남긴다. 응답하지 못한 요청도 본문을 확인할 수 있도록, 요청 본문은 처리하기 전에 읽어 요청 로그에 남긴다.
- 본문은 JSON만 2,000자까지 남긴다. `{서비스}.http-logging.masked-fields`에 적은 필드는 값을 `***`로 가린다. 요청이나 응답에 개인정보 필드를 추가하면 이 설정에도 추가한다. 설정이 없으면 서비스가 시작되지 않는다.
- 해석할 수 없는 JSON과 10KB를 넘는 요청 본문은 가릴 수 없으므로 원문을 남기지 않는다. 쿼리 문자열은 개인정보가 섞일 수 있으므로 남기지 않는다.
- 필터가 응답 본문을 메모리에 모아 두므로, 파일 다운로드처럼 큰 응답이나 스트리밍 API를 추가하면 필터 대상에서 제외한다.

## 상태 확인

Spring Boot Actuator의 상태 확인만 공개한다. 응답에는 상태만 담고 상세 정보는 노출하지 않는다.

| 주소 | 용도 | DB에 연결할 수 없을 때 |
|---|---|---|
| `/actuator/health/liveness` | 실패하면 서버를 재시작한다 | 200 |
| `/actuator/health/readiness` | 실패하면 서버에 요청을 보내지 않는다 | 200 |
| `/actuator/health` | 모니터링에서 전체 상태를 확인한다 | 503 |

- 로드밸런서와 쿠버네티스 readiness probe에는 `/actuator/health/readiness`를 연결한다. `/actuator/health`를 연결하면 DB 장애 때 모든 서버가 한꺼번에 빠져 오류 응답도 할 수 없다.
- DB는 모든 서버가 함께 사용하므로 준비 상태에 넣지 않는다. DB 장애 중에도 요청을 받아 공통 오류 형식으로 응답한다.
- 다른 서비스의 상태는 어느 주소에도 넣지 않는다. 회원 서비스가 멈춰도 상품 조회는 처리할 수 있어야 한다.

## DB 연결

DB 연결은 HikariCP 커넥션 풀로 관리한다. 쿼리와 트랜잭션의 제한 시간은 `spring.jdbc.template`과 `spring.transaction`에서 설정한다. 가상 스레드에서는 동시에 처리하는 요청 수가 스레드 수로 제한되지 않으므로, 풀에서 기다리는 요청이 쌓이지 않도록 대기 시간을 짧게 둔다.

### writer와 reader

영속성 어댑터의 `DataSourceConfiguration`이 writer와 reader에 커넥션 풀을 하나씩 만들고, 트랜잭션 애너테이션에 따라 연결을 고른다.

| 실행하는 곳 | 연결 |
|---|---|
| `@Transactional` | writer |
| `@Transactional(readOnly = true)` | reader |
| `@Transactional` 안에서 부른 `@Transactional(readOnly = true)` | writer. 바깥 트랜잭션을 따른다 |
| 트랜잭션 밖 | reader |

- 주소는 `spring.datasource.writer`와 `spring.datasource.reader`에 적는다. reader를 설정하지 않으면 writer에 연결한다.
- reader 풀은 읽기 전용이다. 변경하는 코드에 `@Transactional`을 빠뜨리면 reader에 연결돼 바로 실패하므로, writer와 reader가 같은 로컬에서도 실수를 찾을 수 있다.
- 연결은 트랜잭션을 시작할 때가 아니라 첫 쿼리를 실행할 때 빌린다.
- reader는 writer의 변경이 늦게 반영될 수 있다. 방금 바꾼 내용을 바로 읽어야 하는 조회나 캐시에 저장할 값을 읽는 조회는 `@Transactional`로 writer에서 읽는다.
- Flyway는 writer에서 실행한다.

### 풀 크기와 제한 시간

풀은 `spring.datasource.writer.hikari`와 `spring.datasource.reader.hikari`에서 따로 설정한다. 지금은 두 값이 같다.

| 설정 | 값 | 넘기면 |
|---|---|---|
| `maximum-pool-size` | writer와 reader에 각각 10개 | 연결이 돌아올 때까지 기다린다 |
| `connection-timeout` | 3초 | 기다리지 않고 실패한다 |
| `connectTimeout` | 3초 | DB 접속을 포기한다 |
| `spring.transaction.default-timeout` | 5초 | 실행 중인 쿼리를 DB에서도 멈추고 롤백한다 |
| `query-timeout` | 3초 | 트랜잭션 밖에서 실행한 쿼리를 DB에서도 멈춘다 |
| `socketTimeout` | 10초 | 응답하지 않는 쿼리를 끊고 연결을 버린다. DB가 완전히 멈추면 트랜잭션을 정리하면서 한 번 더 기다려 최대 20초쯤 걸린다 |
| `leak-detection-threshold` | 5초 | 연결을 빌린 코드의 위치를 `WARN` 로그로 남긴다 |

- 트랜잭션 안에서는 `query-timeout` 대신 트랜잭션에 남은 시간이 쿼리의 제한 시간이 된다. 오래 걸리는 조회나 배치는 `@Transactional(timeout = 30)`처럼 그 메서드에만 시간을 늘린다. `socketTimeout`보다 길게 잡으면 `socketTimeout`이 먼저 끊는다.
- `socketTimeout`은 DB가 멈춰 쿼리를 중단시킬 수도 없을 때 쓰는 마지막 제한이다. 연결만 끊고 DB에서 실행 중인 쿼리는 멈추지 못하므로 트랜잭션 제한 시간보다 길게 둔다.
- DB의 최대 연결 수는 `maximum-pool-size`에 서버 수를 곱한 값보다 커야 한다. 풀을 늘리기 전에 연결을 오래 쓰는 코드가 있는지 먼저 확인한다.
- 트랜잭션 안에서 다른 서비스를 호출하지 않는다. 호출이 끝날 때까지 연결을 붙잡아 풀이 가득 찬다.
- 연결을 얻지 못하거나, DB가 응답하지 않거나, 다른 트랜잭션과 교착에 빠지면 `503 SERVICE_UNAVAILABLE`로 응답한다. 버그로 생긴 `500`과 구분하고, 클라이언트가 잠시 후 다시 요청할 수 있음을 알린다.
- 커밋 응답을 기다리다 연결이 끊기면 DB에는 저장됐을 수 있다. 이때도 `503`으로 응답하므로, 다시 처리되면 안 되는 요청은 클라이언트가 결과를 조회해 확인한 뒤 다시 보낸다.
- Flyway는 풀을 쓰지 않고 따로 연결한다. 오래 걸리는 마이그레이션이 `socketTimeout`에 끊기지 않게 한다.

## 트랜잭션 경계 정의

- 애플리케이션 서비스 메서드 전체가 트랜잭션 단위면 `@Transactional`을 사용한다. 읽기 전용 메서드에는 `@Transactional(readOnly = true)`를 사용한다.
- 메서드 안의 일부 구간만 트랜잭션으로 묶을 때는 `application.support.transaction`의 `TransactionRunner.run(() -> ...)`을 사용한다. 재고처럼 조회 결과가 쓰기 결정을 좌우하면 조회와 쓰기를 같은 구간에 둔다.

`TransactionRunner`는 기본 전파 방식인 `REQUIRED`를 사용한다. 주문하기처럼 외부 호출을 트랜잭션 밖에서 해야 하는 진입점은 활성 트랜잭션이 없는 상태에서 호출한다.

## 목록 조회 모델

자식 컬렉션을 가진 애그리거트의 목록은 애그리거트로 읽지 않는다. Spring Data JDBC는 페이지의 루트마다 자식 행을 따로 조회하고(N+1), 자식을 한 번에 읽는 Single Query Loading은 정렬·페이징 조회에 적용되지 않는다. 목록에 필요한 값만 담은 조회 모델을 도메인 패키지에 `record`로 두고, 영속성 어댑터가 `JdbcClient` SQL로 집계해 읽는다. 예를 들어 내 주문 목록과 운영자 주문 목록은 `OrderSummary`를 반환하며, 총액은 `SUM(order_price * quantity)`로 계산한다.

조회 모델의 계산 규칙이 도메인 규칙과 같아야 하면, 저장소 테스트에서 같은 데이터를 애그리거트로 읽은 값과 비교한다. 동적 조건이 많은 조회가 늘어나면 SQL 문자열 대신 jOOQ 도입을 검토한다.

## 주문 중복 방지

버튼을 두 번 누르거나 같은 요청을 다시 보내도 한 번만 주문하도록, 주문하기는 `Idempotency-Key` 헤더를 필수로 받는다. 클라이언트는 주문마다 키를 새로 만들고, 같은 주문을 다시 보낼 때는 같은 키를 쓴다.

1. 주문하기 전에 `OrderIdempotencyStore.store`로 회원별 키를 저장한다. 이미 있으면 `409 ORDER_REQUEST_DUPLICATED`로 거절한다.
2. 커밋을 시작하기 전에 실패하면 `remove`로 키를 지워 같은 키로 다시 주문할 수 있게 한다. 성공했거나, 커밋하다 실패해 저장됐는지 알 수 없으면 보관 시간이 지날 때까지 둔다.
3. Redis가 저장 결과를 알려 주지 않으면 주문하지 않고, 늦게 저장됐을 수 있는 자기 키를 지운다. 키의 값을 요청마다 다르게 해서 다른 요청의 키는 지우지 않는다.

- 키는 Redis에 없을 때만 저장한다(`SET NX`). 조회와 저장을 나누면 동시에 온 요청이 모두 통과한다.
- 보관 시간은 `commerce.order.idempotency.ttl`에서 정하며 1분이다. 이 시간이 지난 뒤 같은 키로 요청하면 새 주문이 된다. 서버가 처리하다 멈춰 키가 남아도 이 시간이 지나면 다시 주문할 수 있다.
- 거절된 요청에는 앞서 만든 주문 ID를 주지 않는다. 응답을 받지 못한 클라이언트는 내 주문 목록에서 결과를 확인한다.
- Redis에서 확인할 수 없으면 주문하지 않고 `503 ORDER_IDEMPOTENCY_UNAVAILABLE`을 반환한다.

## 주문과 재고의 트랜잭션 경계

상품과 주문은 별도 애그리거트다. 상품이 판매 상태와 재고 변경 규칙을 소유하고, 주문은 주문항목과 주문 상태 전이 규칙을 소유한다. 두 애그리거트가 같은 서비스와 스키마에 있으므로 유스케이스가 변경 전체를 하나의 DB 트랜잭션으로 묶는다.

주문과 주문항목은 각각 식별자를 가지며, 주문 저장소가 두 엔티티를 함께 저장한다. 주문항목에는 상품 ID, 주문 시점의 단가, 수량을 저장한다. 입력 순서는 저장하지 않으며, 주문항목은 항목 ID 오름차순으로 일정하게 반환한다. 주문을 다시 읽을 때 총액은 저장한 단가와 수량으로 계산한다. 주문 변경은 `Order`가 상태 전이 규칙을 검사하며 스스로 바꾸고, 서비스는 바뀐 주문을 `OrderRepository.update(order)`로 저장한다. 서비스가 상태 값을 꺼내 저장소에 전달하지 않는다. 주문항목은 생성 후 바뀌지 않고 주문 상태만 여러 번 바뀌므로, [애그리거트 저장](coding-conventions.md#애그리거트-저장) 규칙에 따라 `save` 대신 `OrderJdbcRepository.updateStatus`(`@Modifying @Query`)로 주문 행만 갱신한다. `orders.version`으로 낙관적 잠금을 적용하며, 조회한 버전과 다르면 `ORDER_CONCURRENT_MODIFICATION`(409)으로 거절한다.

도메인 이벤트는 해당 도메인의 `event` 패키지에 `record`로 정의한다. 공통 인터페이스 `domain.shared.event.DomainEvent`는 발생 시각을 `Instant occurredAt()`으로 제공한다. 예를 들어 `domain.order.event.OrderPlaced`는 주문 ID, 주문자 ID, 주문 시각을 담는다. 이벤트 record는 발생 시각을 받는 생성자와 받지 않는 생성자를 함께 둔다. 시각을 받지 않으면 생성 시점의 `Instant.now()`를 발생 시각으로 쓰고, `OrderPlaced`처럼 저장한 업무 시각이 있으면 그 값을 넘긴다. 애플리케이션 서비스가 발행을 맡는다. 이벤트에는 ID와 발생 시각처럼 일어난 사실만 담고, 휴대폰 번호처럼 후속 처리에 필요한 값은 이벤트를 받는 쪽에서 조회한다.

신규 주문은 DB가 ID를 발급하므로 서비스가 저장 결과로 `OrderPlaced`를 만든다. 취소·발송처럼 이벤트에 필요한 값이 이미 있는 상태 전이는 도메인에서 이벤트를 기록하고, 서비스가 저장 후 발행할 수 있다.

재고는 비관적 잠금, 주문 상태는 낙관적 잠금으로 보호한다.

| 대상 | 방법 | 이유 |
|---|---|---|
| 상품(재고, 가격, 판매 상태) | `ProductRepository.findByIdForUpdate`로 읽으면서 잠근다(`SELECT ... FOR UPDATE`) | 인기 상품은 주문이 자주 겹치고, 겹쳐도 재고가 있으면 모두 성공해야 하므로 차례로 처리한다 |
| 주문 상태 | `orders.version`을 비교한다 | 겹치는 일이 드물고, 겹치면 하나만 성공해야 한다 |

- 상품을 바꾸는 모든 유스케이스(주문, 취소, 정보 수정, 판매 중지·재개, 삭제)는 `findByIdForUpdate`로 읽는다. 취소만 삭제된 상품의 재고도 복원하도록 `findByIdForUpdateIncludingDeleted`로 읽는다. 한 곳이라도 잠그지 않고 읽어 저장하면 그사이 바뀐 재고를 덮어쓴다.
- 잠그는 조회는 컨트롤러도 쓰는 `ProductFinder`에 두지 않고, 변경하는 서비스가 쓰기 트랜잭션 안에서 저장소를 직접 부른다.
- 여러 상품은 상품 ID 순서로 잠근다. 순서가 다르면 서로 기다리다 교착에 빠진다.
- 잠금은 트랜잭션이 끝나면 풀린다. 기다리는 요청도 DB 연결을 차지하므로, 회원 조회처럼 오래 걸리는 일은 잠그기 전에 끝낸다. 트랜잭션 제한 시간을 넘게 기다리면 `503`으로 응답한다.
- 목록과 상세 조회는 잠그지 않으며, 상품이 잠겨 있어도 기다리지 않는다.
- 한 상품에 주문이 크게 몰려 기다리는 시간이 문제가 되면 재고를 여러 행으로 나누거나 조건부 `UPDATE`로 바꾸는 방법을 검토한다.

- **주문하기** — 필요한 회원 조회를 마친 뒤 상품을 잠그고, 판매 상태·가격·재고를 MySQL 기준으로 확인한다. 유스케이스는 확인한 상품 가격과 주문 수량을 `PlaceOrderCommand`에 담아 `Order.place(command, orderedAt)`를 호출한다. 모든 상품의 재고 차감과 주문 저장을 함께 커밋한다. 한 항목이라도 실패하면 전체를 롤백한다.
- **주문 취소** — 요청 회원의 주문을 조회하고 `Order.cancel()`로 주문 완료 상태를 확인해 취소한 뒤, 주문을 먼저 저장하고 재고를 복원한다. 주문 저장의 버전 검사에서 동시 취소 중 한 요청만 통과하므로 재고는 한 번만 복원된다. 같은 상품의 항목은 합쳐서 상품 ID 순서로 `Product.increaseStock`을 호출하며, 판매 중지되거나 삭제된 상품도 복원한다. 취소 상태 변경과 재고 복원은 하나의 트랜잭션으로 커밋한다.
- **알림** — `OrderNotificationService`는 [커밋 후 비동기 처리](#커밋-후-비동기-처리) 규칙에 따라 주문 완료가 커밋되면 별도 스레드에서 `OrderNotificationSender`에 알림톡 발송을 요청한다. 더미 어댑터는 주문 ID만 로그에 기록한다. 발송에 실패하면 주문은 커밋된 상태로 남고 오류를 로그에 기록한다. 주문 취소와 발송 알림도 해당 주문 변경이 커밋된 뒤 처리한다. 주문자 휴대폰 번호는 알림 단계에서 `MemberClient`로 조회하며, 회원 조회에 실패해도 주문 변경은 커밋된 상태로 남는다.
