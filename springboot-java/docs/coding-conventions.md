# Java/Spring Boot 코딩 규칙

## 빈 줄

하나의 처리 단계에 속하는 문장은 붙여 쓰고, 다음 단계로 넘어갈 때 빈 줄 하나를 둔다. 예를 들어 회원을 생성하는 코드와 생성한 회원을 저장하는 코드 사이에 빈 줄을 둔다.

## 생성자 주입

생성자가 의존성을 필드에 할당하는 역할만 할 때는 필드를 `private final`로 선언하고 Lombok의 `@RequiredArgsConstructor`를 사용한다.

## HTTP 요청 검증

요청 DTO의 필수 값과 입력 형식은 Jakarta Bean Validation 제약으로 표현한다. 컨트롤러는 요청 본문에 `@Valid`를 적용해 유효한 요청을 가입 명령 등의 유스케이스 입력으로 변환한다.

## 필수 인자의 null 검사

생성자와 메서드에서 필수 인자의 `null`을 검사하고 `IllegalArgumentException`을 던질 때는 Spring Core의 `org.springframework.util.Assert.notNull`을 사용한다. 메시지에는 어떤 값이 필요한지 명시한다.

```java
Assert.notNull(value, "휴대폰 번호는 필수입니다.");
```

## 오류 및 로그 메시지

예외 메시지와 애플리케이션 로그 메시지는 한글로 작성한다.

## 포트 문서화

진입 포트와 외부 연동 포트의 인터페이스 선언에는 역할을 한글로 간결하게 설명하는 Javadoc을 작성한다. 예를 들어 `MemberRegister`에는 `/** 회원 등록 */`을 붙인다.

## 도메인 객체 생성

신규 가입처럼 업무 의미가 있는 생성은 `Member.register(command, registeredAt)`처럼 도메인 동사를 사용한다. 생성자는 닫고 읽기 접근자는 Lombok `@Getter`로 제공한다. 저장된 값으로 회원을 구성할 때는 `Member.of(...)`를 사용하고, 이 경로에서 DB가 발급한 식별자가 양수인지 검증한다.

## enum 문서화

운영 코드(`src/main/java/`)의 각 enum 상수에는 값의 의미를 설명하는 Javadoc을 작성한다. 중첩 enum에도 적용한다. Claude Code와 Codex의 `Stop` 훅에서 누락을 검사한다.

테스트 코드를 작성할 때는 [테스트 작성 규칙](testing-conventions.md)을 함께 따른다.
