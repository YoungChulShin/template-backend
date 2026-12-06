# 회원 가입 구현 계획

## 함께 진행하는 방식

한 번에 아래 체크포인트 하나만 진행한다. 시작 전에 이번 변경과 확인 방법을 공유하고, 끝나면 실제 변경분과 검증 결과를 보여준다. 사용자가 다음 단계로 진행하자고 하면 이어간다. 커밋 시점도 함께 정한다. 아래의 작업 1~4는 설계와 검증 기준을 찾아보기 위한 묶음이며 실제 진행 단위는 이 체크포인트다.

| 순서 | 한 단계의 결과 | 함께 확인할 내용 |
|---|---|---|
| 1 | 회원 서비스의 Gradle 루트와 Wrapper | 서비스 디렉터리에서 `./gradlew projects`로 독립 루트 이름 확인 |
| 2 | application 모듈과 Java 25 설정 | `:application:build` 성공 |
| 3 | 휴대폰 번호 값 객체 | 두 표기법의 정규화와 잘못된 입력 테스트 |
| 4 | 회원 모델과 가입 입력 규칙 | 이름·성별·가입일시 단위 테스트 |
| 5 | 가입 포트와 서비스 | 테스트용 저장소로 저장 요청과 반환된 회원 확인 |
| 6 | MySQL 테이블과 마이그레이션을 위한 JPA 모듈 | 실제 MySQL에서 필수 컬럼과 유일 제약 확인 |
| 7 | JPA 저장 어댑터 | 저장한 회원의 ID와 DB 행 대조 |
| 8 | 중복 번호 오류 변환 | 해당 번호 유일 제약의 충돌만 중복으로 처리하는지 확인 |
| 9 | web-api 모듈과 가입 성공 응답 | HTTP 테스트로 201과 ID 확인 |
| 10 | HTTP 입력 및 중복 오류 응답 | 잘못된 입력은 400, 중복 번호는 409 확인 |
| 11 | 가입 OpenAPI 명세 | 필드·예시·응답을 HTTP 테스트와 대조 |
| 12 | bootstrap 조립 | 실제 MySQL에 연결한 서버에서 가입 성공 확인 |
| 13 | 동시 가입 검증 | 요청 두 건에 201·409 각각 한 번, 저장 한 건 확인 |
| 14 | 아키텍처 검증 | ArchUnit으로 의존성 경계 확인 |
| 15 | 로컬 실행 안내 | README만 따라 빌드·가입·재기동 후 중복 거부 확인 |

**Goal:** 회원 가입 요청을 처리하고 같은 휴대폰 번호의 동시 요청에서도 회원 한 명만 생성한다.

**Architecture:** 회원 서비스는 독립 Gradle 프로젝트다. bootstrap은 application과 두 어댑터를 조립한다. API 어댑터는 가입 포트를 호출하고 JPA 어댑터는 저장 포트를 구현한다.

**Tech Stack:** Java 25, Spring Boot 4.2.0, 가상 스레드, Spring MVC, Spring Data JPA, MySQL. 구현 도구로 Flyway와 MySQL Testcontainers를 사용한다.

**Spec:** [회원 가입 설계](../specs/2026-11-29-springboot-java-member-design.md)

## Global Constraints

- 서비스 루트는 `springboot-java/member-service/`다. 아래 파일과 명령은 이 경로 기준이다.
- 기본 패키지는 `com.example.member`로 정한다. Java 파일은 해당 모듈의 표준 Gradle 소스 트리 아래 패키지 경로에 둔다.
- 필수 입력은 이름, 휴대폰 번호, 성별이다. 번호는 하이픈 제거 후 ASCII 숫자만 허용한다. 성별은 정확히 `MALE`, `FEMALE` 중 하나여야 한다.
- 외부 API는 `POST /api/v1/members` 하나다. 성공 시 201과 ID, 입력 오류는 400, 휴대폰 번호 중복은 409다.

## Review Focus

- 하이픈만 있는 번호와 전각 숫자는 정규화 후에도 유효한 번호가 아니다 (작업 1).
- 성별에 소문자·숫자·null을 전달하거나 필드를 생략하면 400이다 (작업 3).
- 하이픈 유무만 다른 번호가 동시에 들어와도 한 행만 남는다 (작업 4).
- 휴대폰 번호 유일 제약 외의 DB 오류는 중복 번호로 보고하지 않는다 (작업 2).
- 이미 초기화한 DB에서 재기동해도 기존 회원과 유일 제약이 유지된다 (작업 4).

---

### 작업 1. 가입 유스케이스와 서비스 빌드

**파일** — 루트의 `settings.gradle.kts`, `build.gradle.kts`, Gradle Wrapper와 네 모듈의 `build.gradle.kts`. 모듈 경로는 `application`, `bootstrap/bootstrap-api`, `adapter-driving/adapter-driving-web-api`, `adapter-driven/adapter-driven-jpa`다. application의 `application.domain.member`에 Member, Gender, PhoneNumber, RegisterMemberCommand, DuplicatePhoneNumberException을 두고, `application.port.driving.member`에 MemberRegister, `application.port.driven.member`에 MemberRepository, `application.service.member`에 MemberRegisterService를 둔다.

**인터페이스** — `MemberRegister.register(RegisterMemberCommand command) → Member`, `MemberRepository.save(Member member) → Member`. 가입 명령은 `String name`, `PhoneNumber phoneNumber`, `Gender gender`를 담는다. Web API 어댑터가 요청의 휴대폰 번호 문자열을 `PhoneNumber`로 변환해 명령을 만들고, 서비스는 같은 명령을 `Member.register(command, clock.instant())`에 전달한다. 저장 포트는 DB가 발급한 ID가 담긴 회원을 반환하고, 가입 서비스는 그 회원을 호출자에게 반환한다.

- [ ] Java 25 도구 체인과 독립 Wrapper를 구성하고 application에 단위 테스트를 추가한다. `PhoneNumberTest`에서 두 표기법의 정규값이 같고 하이픈만 있는 값과 전각 숫자가 거부되는지 검증한다. `MemberTest`에서 빈 이름 거부를 검증한다. `MemberRegisterTest`에서 저장 포트에 전달된 가입일시와 저장 포트가 반환한 회원이 가입 결과로 전달되는지 검증한다.
- [ ] `./gradlew :application:test`를 실행해 미구현으로 실패하는 것을 확인한다.
- [ ] 도메인 값 검증에는 Spring Core 유틸리티를 사용할 수 있다. 서비스가 트랜잭션을 열고 저장 포트를 호출한다.
- [ ] 동일 명령이 성공하는지 확인한다.

### 작업 2. MySQL 저장 및 중복 식별

**파일** — JPA 모듈의 `adapter.driven.jpa.member` 패키지에 MemberJpaEntity, MemberJpaAdapter, MemberJpaRepository, JpaAdapterConfiguration을 둔다. 리소스에는 `db/migration/V1__create_members.sql`과 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`를 둔다.

**인터페이스** — 작업 1의 MemberRepository를 구현한다. MySQL이 생성하는 BIGINT 기본 키와 이름, 정규화된 번호, 성별, UTC 가입일시를 저장한다. 번호 유일 제약의 이름은 `uk_members_phone_number`로 고정한다.

- [ ] 실제 MySQL 컨테이너에서 마이그레이션을 적용하는 `MemberJpaAdapterTest`를 작성한다. 저장 결과의 ID와 행을 대조하고 같은 번호의 두 번째 저장이 DuplicatePhoneNumberException인지 확인한다. 다른 제약의 실패가 이 예외로 변환되지 않는지도 검사한다.
- [ ] `./gradlew :adapter-driven:adapter-driven-jpa:test`로 실패를 확인한다.
- [ ] Flyway 마이그레이션으로 필수 컬럼, 성별 허용값, 번호 유일 제약을 생성한다. JPA 어댑터가 flush 시점에 해당 번호 제약의 충돌을 구분하게 한다. 자동 구성에서 엔티티·리포지토리·어댑터를 등록한다.
- [ ] 같은 명령으로 통과를 확인한다.

### 작업 3. 외부 가입 API

**파일** — Web API 모듈의 `adapter.driving.web.api.member`에 MemberRegistrationController를 둔다. 공통 예외 처리기 ApiExceptionHandler는 `adapter.driving.web.api.error`에 둔다. `member.dto`에 RegisterMemberRequest와 RegisterMemberResponse를 둔다. WebApiConfiguration을 자동 구성 imports에 등록한다. 컨트롤러와 DTO에서 springdoc-openapi로 명세를 생성하고, 실행 모듈에서 Swagger UI로 제공한다.

**인터페이스** — 컨트롤러는 JSON 요청을 작업 1의 명령으로 변환한다. RegisterMemberResponse는 가입 결과인 Member에서 공개할 필드를 선택한다. 현재 성공 응답은 `{"id": 1}` 형식이다. 중복 가입 시 ApiExceptionHandler는 HTTP 409와 ProblemDetail을 반환한다. detail은 예외 메시지이며, 확장 필드 code는 회원 서비스 공통 `application.domain.error.ErrorCode`에 정의된 코드 문자열이다.

- [ ] `MemberRegistrationControllerTest`로 201과 ID, 누락·null·빈 입력, 잘못된 성별 문자열과 숫자 입력의 400을 검증한다. 중복 가입의 409와 오류 코드 `DUPLICATE_PHONE_NUMBER`는 작업 4의 HTTP 통합 테스트에서 검증한다. 숫자 입력이 enum 순번으로 변환되는 경우도 거부한다.
- [ ] `./gradlew :adapter-driving:adapter-driving-web-api:test`로 실패를 확인한다.
- [ ] HTTP 매핑과 오류 변환을 구현한다. OpenAPI에 필수 필드, 성별 enum, 정규화 예시, 201·400·409 응답 본문을 기록한다.
- [ ] 같은 명령으로 통과를 확인한다.

### 작업 4. 실행 조립과 동시성 검증

**파일** — bootstrap 모듈의 `bootstrap.api.MemberApplication`, `src/main/resources/application.yml`, 통합 테스트 MemberRegistrationIntegrationTest와 ArchitectureTest. 서비스 루트에 로컬 MySQL용 `compose.yaml`과 `README.md`를 둔다.

**인터페이스** — bootstrap은 application을 컴파일 의존성으로, 두 어댑터를 runtimeOnly로 가져온다. 외부 검증은 실행 중인 서버와 MySQL을 대상으로 한다.

- [ ] 통합 테스트에서 실제 HTTP 호출로 가입하고 반환 ID의 DB 행과 입력을 대조한다. 두 스레드가 동시에 같은 번호를 서로 다른 표기법으로 전송한 뒤 상태 코드가 201·409 각 한 개이고 DB에 정규화된 번호 한 행만 있는지 확인한다. 400 입력은 행 수를 바꾸지 않아야 한다.
- [ ] ArchitectureTest에서 도메인·포트의 웹·영속성 기술 의존, 어댑터 간 참조, API 어댑터의 서비스 구현체 참조를 검사한다. `./gradlew :bootstrap:bootstrap-api:test`로 조립 전 실패를 확인한다.
- [ ] 실행점에서 서비스 빈 등록 범위와 가상 스레드 설정을 적용하고 DB 연결값을 환경 변수로 받는다. README에 MySQL 기동, 빌드, 실행, 가입 요청 예시를 기록한다.
- [ ] `./gradlew clean build` 성공 후 README대로 실행해 가입을 확인한다. 같은 DB로 서비스를 재기동하고 같은 번호로 요청해 409와 기존 행 보존을 확인한다.
