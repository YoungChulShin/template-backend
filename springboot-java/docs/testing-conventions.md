# Java/Spring Boot 테스트 작성 규칙

## 테스트 검증

JUnit 테스트의 검증문에는 AssertJ를 사용한다. 값은 `assertThat(실제값).isEqualTo(기댓값)`으로 비교하고, 예외는 `assertThatIllegalArgumentException().isThrownBy(...)`처럼 기대하는 예외 타입을 명시한다.

## 테스트 픽스처 사용

반복되는 정상 입력은 도메인별 테스트 픽스처에서 Instancio로 생성한다. 잘못된 입력이나 고정된 시각처럼 결과를 결정하는 값은 테스트에 명시한다.

테스트에 필요한 객체를 바로 만드는 팩터리를 사용한다. 예를 들어 저장소 테스트에서는 `MemberFixture.createMember(registeredAt)`로 회원을 준비한다. 가입 요청과 같은 값으로 회원을 만들어야 하면 `createMember(command, registeredAt)`에 기존 명령을 전달한다.

여러 Gradle 모듈에서 사용하는 픽스처는 소유 모듈의 `src/testFixtures/java`에 두고, 사용하는 모듈에서 `testImplementation(testFixtures(project(":application")))`처럼 테스트 의존성으로 연결한다.

## 포트 테스트

유스케이스 테스트는 진입 포트의 패키지에 두고 포트 이름을 따라 명명한다. 예를 들어 `MemberRegisterTest`는 `MemberRegister.register(...)`를 호출해 가입 계약을 검증한다.

저장 요청 기록과 반환값 지정 등 테스트용 저장소의 동작이 필요하면 `FakeMemberRepository`처럼 별도의 테스트 클래스로 분리한다.

## JDBC 저장소 테스트

- 영속성 어댑터는 `@DataJdbcTest`로 검증한다. MySQL 컨테이너의 이미지와 데이터소스 연결 설정은 `MySqlContainerTest` 같은 테스트 상위 클래스에서 관리한다.
- 저장 포트와 재조회에 사용할 JDBC 리포지토리는 테스트 클래스의 `@Autowired` 필드로 주입한다. 저장은 포트로 호출하고, 발급된 ID를 사용해 JDBC 리포지토리로 다시 읽어 저장 결과를 검증한다. 패키지 전용 리포지토리 타입을 사용하는 테스트는 어댑터 패키지에 둔다.
- 스키마와 매핑의 일치를 자동으로 검증하는 기능이 없으므로, 저장·재조회 테스트가 매핑된 모든 컬럼을 왕복하도록 작성한다. 일시처럼 변환 규칙이 있는 값은 SQL로 저장된 컬럼 값을 직접 확인한다. 저장소 테스트 JVM은 `Asia/Seoul` 시간대로 실행해, 일시 변환이 JVM 시간대에 의존하면 테스트가 실패하도록 한다.
- 커밋된 행을 확인하는 테스트에서는 테스트 트랜잭션을 해제해 재조회가 별도 트랜잭션에서 실행되도록 한다. 테이블 제약 자체를 확인하는 마이그레이션 테스트에서는 SQL을 직접 사용한다.

## HTTP 통합 테스트

- API를 추가하거나 기존 API의 HTTP 계약을 변경할 때는 같은 변경에서 해당 엔드포인트의 HTTP 통합 테스트를 추가하거나 갱신한다. 성공 시의 HTTP 상태와 응답 본문을 검증하고, 문서화한 주요 오류 케이스의 HTTP 상태와 오류 코드도 검증한다. 기존 API를 변경할 때는 변경된 동작을 재현하는 케이스를 포함한다.
- 실행 모듈에서 `@SpringBootTest`의 임의 포트로 서비스를 띄우고 실제 HTTP 요청으로 검증한다. 서버 기동, MySQL과 Redis Testcontainers 연결, HTTP 클라이언트 준비는 `HttpIntegrationTest` 같은 상위 클래스에서 관리한다.
- 쓰기 요청의 결과를 조회할 수 있는 API가 있으면 반환된 식별자로 그 API를 호출해 검증한다. 조회 API가 아직 없거나 저장된 행 수처럼 API에서 관찰할 수 없는 결과를 확인해야 할 때는 DB를 조회할 수 있다.
- 중복 생성 방지, 멱등성, 재고 차감처럼 동시 요청에도 지켜야 할 규칙이 있으면 실제 HTTP 요청을 동시에 보내 각 응답과 최종 저장 상태를 검증한다.
- 비동기 작업의 결과는 Awaitility의 `await().untilAsserted(...)`로 기다려 검증한다. 실행되지 않아야 하는 작업은 늦은 실행을 놓치지 않도록 `during(...)`으로 일정 시간 지켜본다.

## 외부 HTTP 어댑터 테스트

외부 서비스 응답의 필수 값 검증과 오류 변환은 해당 어댑터 모듈에서 검증한다. `MemberHttpClientTest`는 Spring HTTP Service 프록시를 거쳐 빈 응답 본문과 휴대폰 번호의 누락·공백이 조회 실패로 처리되는지 확인한다. 주문 HTTP 통합 테스트는 회원 조회 실패가 주문 API의 HTTP 상태와 오류 코드로 전달되는지 확인한다.

재시도, 동시 호출 제한, 서킷 브레이커는 `MemberHttpResilienceTest`처럼 Spring 컨텍스트에서 만든 어댑터로 실제 HTTP 서버를 호출하고, 서버가 받은 요청 수로 검증한다. 프록시를 직접 만들면 애너테이션이 적용되지 않는다.

외부 서비스 조회를 캐시하면 HTTP 통합 테스트에서 테스트 서버가 받은 요청 수로 캐시 여부를 확인한다. 캐시는 테스트 메서드 사이에 남으므로, 호출 여부를 확인하는 테스트는 다른 테스트가 쓰지 않는 ID를 사용한다.

## 아키텍처 테스트

서비스의 실행 모듈에서 ArchUnit으로 운영 클래스의 [의존성 경계](architecture.md#애플리케이션-패키지)를 검증한다. 애플리케이션과 어댑터를 조립하는 모듈에 두고, 테스트 코드와 픽스처는 검사 대상에서 제외한다. Spring 애플리케이션이나 DB를 띄우지 않고 일반 JUnit 테스트로 실행하며 Gradle `check`와 `build`에 포함한다.

모듈이나 패키지 경계를 추가하거나 변경할 때는 새 구조가 아키텍처 테스트에 포함되는지 확인한다. 회원 서비스의 `MemberArchitectureTest`와 상품·주문 서비스의 `CommerceArchitectureTest`를 참고한다.

## 테스트 이름

JUnit 테스트 메서드에는 검증하는 동작을 설명하는 `@DisplayName`을 작성한다. 매개변수화 테스트에도 같은 규칙을 적용한다.

Claude Code와 Codex의 `Stop` 훅은 응답을 마치기 전에 `springboot-java/` 아래 각 모듈의 `src/test/java/`를 검사한다. 테스트 메서드에서 `@DisplayName`이 빠지면 파일·줄 번호와 메서드명을 출력한다. 클래스에 붙인 `@DisplayName`은 메서드 검사에 포함되지 않는다.

저장소 루트에서 같은 검사를 직접 실행할 수 있다.

```sh
java springboot-java/scripts/CheckJavaConventions.java springboot-java
```
