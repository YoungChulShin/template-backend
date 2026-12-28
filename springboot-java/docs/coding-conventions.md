# Java/Spring Boot 코딩 규칙

## Java 포맷 검사

각 서비스의 Java 소스, 테스트, 테스트 픽스처에 Spotless와 Palantir Java Format을 적용한다. 서비스 디렉터리에서 `./gradlew spotlessApply`로 자동 정리하고 `./gradlew spotlessCheck`로 검사할 수 있다. Gradle `check`와 `build`에도 포맷 검사가 포함된다.

커밋 전에 검사하려면 저장소를 클론한 뒤 루트에서 `git config --local core.hooksPath .githooks`를 한 번 실행한다. Git `pre-commit` 훅은 서비스의 Java 파일이나 Gradle·JDK 설정이 스테이징되면 해당 서비스를 검사한다. `springboot-java`의 공통 빌드 설정이 스테이징되면 두 서비스를 함께 검사한다. 포맷 위반이 있으면 `spotlessApply`로 정리한 뒤 수정한 파일을 다시 스테이징한다.

## 빈 줄

하나의 처리 단계에 속하는 문장은 붙여 쓰고, 다음 단계로 넘어갈 때 빈 줄 하나를 둔다. 예를 들어 회원을 생성하는 코드와 생성한 회원을 저장하는 코드 사이에 빈 줄을 둔다. 유스케이스에서 애그리거트 조회, 상태 변경, 저장, 이벤트 발행은 한 줄씩이어도 각각 다른 단계이므로 빈 줄로 구분한다.

검증도 확인하는 업무 규칙이 달라지면 빈 줄로 구분한다. 예를 들어 상품 재고를 차감할 때 주문 수량 검증, 판매 상태 확인, 재고 확인 사이에 빈 줄을 둔다.

## 주석

코드나 설정만 봐도 알 수 있는 내용은 주석으로 적지 않는다. 이름으로 뜻을 드러낼 수 있으면 주석 대신 이름을 고친다. `application.yml`과 `compose.yaml` 같은 설정 파일에도 적용한다.

주석은 코드만으로 알 수 없고, 모르면 잘못 고칠 수 있는 내용에만 단다. 예를 들어 그렇게 한 이유, 지켜야 하는 순서, 함께 바꿔야 하는 곳을 적는다. 전체 동작과 설계 배경은 주석 대신 문서에 적는다.

포트의 Javadoc과 enum 상수의 설명처럼 이 문서에서 따로 요구하는 주석은 그 규칙을 따른다.

## 생성자 주입

생성자가 의존성을 필드에 할당하는 역할만 할 때는 필드를 `private final`로 선언하고 Lombok의 `@RequiredArgsConstructor`를 사용한다.

## HTTP 컨트롤러

같은 리소스의 관련 엔드포인트는 한 컨트롤러에 둔다. 공통 경로는 클래스의 `@RequestMapping`에 선언하고, 메서드에서 HTTP 메서드와 하위 경로를 지정한다. 예를 들어 `MemberController`는 `/api/v1/members` 아래에서 가입과 조회를 각각의 진입 포트에 위임한다.

## HTTP 요청 검증

요청 DTO의 필수 값과 입력 형식은 Jakarta Bean Validation 제약으로 표현한다. 컨트롤러는 요청 본문에 `@Valid`를 적용해 유효한 요청을 가입 명령 등의 유스케이스 입력으로 변환한다.

저장 모델의 길이 제한을 API에 적용할 때는 정규화 후 저장되는 값을 기준으로 요청 단계에서 검증한다. 제한을 초과한 요청에는 입력 오류를 반환하고, OpenAPI에도 같은 제약을 명시한다.

## 요청·응답 DTO 이름

HTTP 요청·응답 DTO는 엔드포인트의 `operationId`를 PascalCase로 바꾼 이름에 `Request` 또는 `Response`를 붙인다. 예를 들어 `findOrder`는 `FindOrderResponse`, `listProducts`는 `ListProductsResponse`, `updateProductInfo`는 `UpdateProductInfoRequest`와 `UpdateProductInfoResponse`를 사용한다.

엔드포인트마다 별도의 DTO를 둔다. 컨트롤러는 DTO를 `ApiResponse`로 감싸 반환한다. 목록 엔드포인트의 DTO는 항목 하나를 나타내며 `ApiResponse<PageResponse<ListOrdersResponse>>`처럼 반환한다. 하위 항목처럼 응답 안에 반복되는 구조는 다른 엔드포인트의 DTO를 재사용하지 않고 `FindOrderResponse.Item`처럼 해당 DTO 안의 중첩 `record`로 선언한다. springdoc은 중첩 `record`의 스키마 이름을 단순 클래스명으로 정해 같은 이름의 스키마를 하나로 덮어쓰므로, 중첩 `record`에는 `@Schema(name = "FindOrderResponseItem")`처럼 바깥 DTO 이름을 붙인 스키마 이름을 지정한다.

## HTTP 헤더 이름

직접 정의하는 헤더에는 [RFC 6648](https://www.rfc-editor.org/rfc/rfc6648)의 권장에 따라 `X-`를 붙이지 않는다. `User-Id`, `Trace-Id`처럼 단어의 첫 글자를 대문자로 쓰고 하이픈으로 잇는다. 널리 쓰이는 이름이 있으면 그 이름을 쓴다.

## 요청 사용자 식별

`User`는 API를 호출한 사용자다. 지금은 사용자가 회원뿐이므로 `User.id`를 회원 ID로 쓴다. 운영자 권한을 도입하면 사용자 유형을 추가하고, 운영자 ID를 회원 ID로 쓰지 않도록 구분한다.

인증을 붙이기 전까지 게이트웨이가 인증을 마치고 `User-Id` 헤더를 채운다고 가정한다. 사용자를 알아야 하는 API는 컨트롤러 메서드에서 `User`를 파라미터로 받고, 헤더를 직접 읽거나 요청 본문으로 회원 ID를 받지 않는다. `UserArgumentResolver`가 헤더를 `User`로 바꾸고, `UserHeaderDocumentation`이 OpenAPI에 헤더를 추가한다.

- `User`는 `domain.user`에 두고, 헤더를 읽는 코드는 진입 어댑터의 `support.auth` 패키지에 둔다. 컨트롤러는 `User`를 그대로 진입 포트에 넘긴다(예: `OrderCanceler.cancel(user, orderId)`). 외부 연동 포트와 애그리거트는 `User` 대신 회원 ID를 받는다.
- 컨트롤러, 진입 포트, 서비스에서 `User`를 받는 메서드는 `User`를 항상 첫 번째 파라미터로 둔다.
- 헤더가 없거나 유효하지 않으면 `400 INVALID_REQUEST`를 반환한다.
- 다른 회원의 자원을 요청하면 존재를 드러내지 않도록 없는 자원과 같은 404를 반환한다. 예를 들어 `OrderFinder.find(user, orderId)`는 다른 회원의 주문에 `ORDER_NOT_FOUND`를 반환한다.

## HTTP API 문서화

컨트롤러의 `@RequestMapping`에는 `produces = MediaType.APPLICATION_JSON_VALUE`를 지정한다. 빠뜨리면 JSON을 받지 않는 요청을 처리한 뒤에야 `406`으로 응답한다.

컨트롤러에 엔드포인트를 추가하거나 기존 엔드포인트의 HTTP 계약을 변경할 때는 같은 변경에서 Swagger 문서 어노테이션을 작성하거나 갱신한다. springdoc-openapi는 컨트롤러와 DTO에서 OpenAPI 명세를 생성한다.

- `@Operation`에 한글 요약과 고유한 `operationId`를 작성한다. 기존 엔드포인트의 `operationId`는 유지한다.
- 성공 응답은 반환 타입(`ApiResponse<FindOrderResponse>`)과 `@ResponseStatus`에서 자동으로 문서화된다. 클라이언트가 처리해야 하는 오류는 `@ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.ORDER_NOT_FOUND})`처럼 오류 코드로 적는다. HTTP 상태, 설명, 응답 예시는 오류 코드에서 만들어진다.
- 오류 코드를 추가하면 진입 어댑터의 `ErrorStatus`에 HTTP 상태를 정한다. 실제 응답과 OpenAPI 문서가 이 값을 함께 쓰며, 빠뜨리면 컴파일되지 않는다.
- `ApiResponse`는 공통 응답 타입이다. 이름이 같은 Swagger의 `@ApiResponse`는 컨트롤러에서 쓰지 않는다.
- 요청·응답 DTO는 `@Schema`로 필드 설명, 예시, 허용값 등 타입과 검증 어노테이션만으로 전달하기 어려운 정보를 보완한다.
- 외부 클라이언트에 영향을 주는 API 추가·변경·삭제는 서비스의 `CHANGELOG.md`에 API 버전별로 기록한다. 각 항목의 제목에는 버전과 날짜를 `v1.0.0 (2026-12-06)` 형식으로 적는다. 이 문서는 OpenAPI 소개에 포함되어 Swagger UI와 Redoc에 표시된다.
- 실행 중인 서비스의 `/swagger-ui.html`에서 경로, 요청 필드, 응답 상태와 예시를 확인한다. API를 추가하거나 계약을 변경할 때는 같은 변경에서 [HTTP 통합 테스트](testing-conventions.md#http-통합-테스트)를 추가하거나 갱신한다.

## 필수 인자의 null 검사

생성자와 메서드에서 필수 인자의 `null`을 검사하고 `IllegalArgumentException`을 던질 때는 Spring Core의 `org.springframework.util.Assert.notNull`을 사용한다. 메시지에는 어떤 값이 필요한지 명시한다.

```java
Assert.notNull(value, "휴대폰 번호는 필수입니다.");
```

## 오류 및 로그 메시지

예외 메시지와 애플리케이션 로그 메시지는 한글로 작성한다.

## 포트 문서화

진입 포트와 외부 연동 포트의 인터페이스 선언에는 역할을 한글로 간결하게 설명하는 Javadoc을 작성한다. 예를 들어 `MemberRegister`에는 `/** 회원 등록 */`을 붙인다.

## 도메인 값 객체

도메인 모델이나 포트의 명령·반환 타입을 정하기 전에 [도메인 정의](../../docs/domain.md)와 [용어사전](../../docs/glossary.md)을 보고 값의 단위, 허용 범위, 정규화 방식, 동등성 기준을 확인한다. 값 자체에 이런 업무 규칙이 있으면 기존 값 객체를 우선 재사용하고, 적절한 타입이 없으면 값 객체로 표현한다. 개별 필드에만 적용되는 단순 제약은 그 필드를 소유한 모델에서 검증할 수 있다.

도메인에 전달하는 값은 어댑터에서 변환한다. 예를 들어 요청 DTO의 `BigDecimal` 가격은 `Money`로 만들어 `RegisterProductCommand`에 담고, 휴대폰 번호 문자열은 `PhoneNumber`로 변환한다. 값의 검증과 비교 규칙은 해당 값 객체에서 관리한다.

## 도메인 객체 생성

신규 가입처럼 업무 의미가 있는 생성은 `Member.register(command, registeredAt)`처럼 도메인 동사를 사용한다. 생성자는 닫고 읽기 접근자는 Lombok `@Getter`로 제공한다. 저장된 값으로 회원을 구성할 때는 `Member.of(...)`를 사용하고, 이 경로에서 DB가 발급한 식별자가 양수인지 검증한다.

### 도메인 생성 명령

도메인 객체를 생성하는 업무 입력이 여러 개면 명령 객체로 묶는다. 명령은 해당 도메인 패키지의 `record`로 선언하고, 동작과 대상을 순서대로 써서 `RegisterMemberCommand`, `PlaceOrderCommand`처럼 이름을 짓는다. 명령의 필드에는 `PhoneNumber`, `Money`처럼 해당 값을 표현하는 도메인 타입을 사용한다.

생성 메서드는 명령 객체를 그대로 받는다. 애플리케이션이 정하는 가입·주문 시각은 `Member.register(command, registeredAt)`, `Order.place(command, orderedAt)`처럼 별도 인자로 전달한다.

## 엔티티 공통 부모

애그리거트 루트는 `application.domain.BaseEntity`를 상속한다. ID, 생성 시각, 수정 시각과 비교 방법을 제공한다. 서비스를 따로 빌드하므로 서비스마다 하나씩 둔다.

- ID와 시각은 저장할 때 Spring Data가 채운다. setter를 두지 않으며, 저장하기 전에는 `null`이다. `save`에 넘긴 객체에도 채워지므로 같은 객체를 다시 `save`하지 않는다. 저장된 값은 `save`가 반환한 객체에서 읽는다.
- 종류와 ID가 같으면 같은 엔티티로 본다. 저장하기 전의 엔티티는 자기 자신과만 같다.
- 하위 엔티티는 상속하지 않는다. Spring Data JDBC가 시각을 루트에만 채운다.
- 일부 엔티티에만 필요한 값은 `BaseEntity`에 넣지 않는다. 예를 들어 낙관적 잠금 버전은 `Order`에 둔다.
- 생성 시각과 수정 시각은 추적용이다. 업무에서 쓰는 시각은 `registeredAt`, `orderedAt`처럼 따로 둔다.

### 삭제할 수 있는 엔티티

삭제할 수 있는 애그리거트 루트는 `BaseEntity` 대신 `StatefulEntity`를 상속한다. 행을 지우지 않고 `delete()`로 `entityStatus`를 `DELETED`로 바꾼 뒤 `update`로 저장한다. 리포지토리의 `delete` 메서드는 쓰지 않는다.

- Spring Data JDBC는 삭제된 행을 자동으로 빼지 않는다. 영속성 어댑터의 모든 조회에 `EntityStatus.ACTIVE` 조건을 넣고, 서비스는 삭제 여부를 직접 검사하지 않는다.
- 삭제된 엔티티도 읽어야 하는 조회는 `findByIdForUpdateIncludingDeleted`처럼 이름에 드러낸다.
- 조회를 추가하면 삭제한 엔티티가 빠지는지 테스트한다.

## 애그리거트 저장

영속성 어댑터는 애그리거트를 루트 단위로 `save`해 저장하는 것을 기본으로 한다. Spring Data JDBC는 이전 상태를 추적하지 않으므로, 이미 저장된 루트를 `save`하면 루트를 갱신하고 하위 엔티티를 모두 삭제한 뒤 같은 ID로 다시 삽입한다.

하위 엔티티가 생성 후 바뀌지 않고 루트 컬럼만 바뀌는 애그리거트는 하위 엔티티의 삭제·재삽입으로 쓰기, 잠금, binlog가 늘어나므로 `save` 대신 Spring Data JDBC 리포지토리에 `@Modifying @Query`로 루트 컬럼만 갱신하는 메서드를 선언한다. 주문의 상태 변경이 여기에 해당한다.

- 변경 쿼리는 이벤트와 콜백을 거치지 않는다. 낙관적 잠금의 버전 비교와 증가, 수정 시각처럼 `save`가 처리하던 값은 쿼리에 직접 쓴다.
- 변경 쿼리는 갱신 여부를 `boolean`으로 반환하고, 어댑터가 `false`를 동시 변경 같은 도메인 예외로 변환한다.
- 서비스와 도메인은 저장 방식과 관계없이 애그리거트를 변경한 뒤 저장 포트의 `update(aggregate)`를 호출한다. 바뀐 값을 꺼내 저장 포트에 따로 전달하지 않는다.
- 다른 테이블이 하위 엔티티를 외래 키로 참조해야 하거나 하위 엔티티가 독립적으로 자주 바뀌면, 저장 방식보다 애그리거트 경계를 먼저 다시 검토한다.

## 하위 엔티티 캡슐화

하위 엔티티는 애그리거트 루트를 통해서만 만들고 바꾼다. 루트가 애그리거트 전체의 불변식을 지키기 때문이다.

- 하위 엔티티의 생성자와 변경 메서드는 package-private로 두고, 같은 패키지의 루트만 호출한다. 예를 들어 `OrderItem`의 생성자는 `Order.place`만 호출한다.
- 조회 메서드는 public으로 둘 수 있다. 반환값은 원시값, 불변 값 객체, 불변 컬렉션처럼 호출자가 내부 상태를 바꿀 수 없는 값이어야 한다.
- 루트는 하위 엔티티 컬렉션을 수정할 수 없는 형태로 내보낸다. 예를 들어 `Order.getItems()`는 복사본을 반환한다.

## 다른 애그리거트 참조

애그리거트는 다른 애그리거트를 객체가 아니라 ID로 참조한다.

- 같은 서비스의 애그리거트는 Spring Data JDBC의 `AggregateReference<대상, ID>`로 참조한다. 예를 들어 주문항목은 상품을 `AggregateReference<Product, Long>`으로 참조한다. 필드 이름이 컬럼 이름을 정하므로 `productId`처럼 컬럼에 맞는 이름을 쓴다.
- 참조 타입은 애그리거트 안에만 둔다. 필드 getter는 숨기고 ID 값을 반환하는 getter(`getProductId()`)를 제공한다. 명령, 포트, HTTP DTO는 ID 값을 쓴다. 그래야 진입 어댑터와 서비스가 Spring Data JDBC 타입을 알 필요가 없다.
- 다른 서비스의 애그리거트(주문의 회원 등)는 참조할 클래스가 없으므로 ID 값(`long memberId`)으로 둔다.

## 현재 시각

`Clock` 빈을 두지 않는다. 서비스가 `Instant.now()`로 현재 시각을 구해 도메인에 인자로 넘긴다(예: `Order.place(command, Instant.now())`). `BaseEntity`의 생성·수정 시각은 저장할 때 영속성 어댑터가 정한다. 도메인은 현재 시각을 직접 구하지 않고 인자로 받으므로, 도메인과 저장소 테스트는 고정 시각을 넘겨 검증한다. 서비스 테스트에서 현재 시각은 호출 전후 시각 사이에 있는지로 검증한다. 시각에 따라 결과가 달라지는 규칙(만료, 기한 등)을 서비스나 HTTP 테스트에서 고정해야 할 때 `Clock` 주입을 다시 검토한다.

## enum 문서화

운영 코드(`src/main/java/`)의 각 enum 상수에는 값의 의미를 설명하는 Javadoc을 작성한다. 중첩 enum에도 적용한다. Claude Code와 Codex의 `Stop` 훅에서 누락을 검사한다.

테스트 코드를 작성할 때는 [테스트 작성 규칙](testing-conventions.md)을 함께 따른다.
