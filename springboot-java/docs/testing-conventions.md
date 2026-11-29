# Java/Spring Boot 테스트 작성 규칙

## 테스트 검증

JUnit 테스트의 검증문에는 AssertJ를 사용한다. 값은 `assertThat(실제값).isEqualTo(기댓값)`으로 비교하고, 예외는 `assertThatIllegalArgumentException().isThrownBy(...)`처럼 기대하는 예외 타입을 명시한다.

## 테스트 픽스처 사용

반복되는 정상 입력은 도메인별 테스트 픽스처에서 Instancio로 생성한다. 잘못된 입력이나 고정된 시각처럼 결과를 결정하는 값은 테스트에 명시한다.

## 포트 테스트

유스케이스 테스트는 진입 포트의 패키지에 두고 포트 이름을 따라 명명한다. 예를 들어 `MemberRegisterTest`는 `MemberRegister.register(...)`를 호출해 가입 계약을 검증한다.

## 테스트 이름

JUnit 테스트 메서드에는 검증하는 동작을 설명하는 `@DisplayName`을 작성한다. 매개변수화 테스트에도 같은 규칙을 적용한다.

Claude Code와 Codex의 `Stop` 훅은 응답을 마치기 전에 `springboot-java/` 아래 각 모듈의 `src/test/java/`를 검사한다. 테스트 메서드에서 `@DisplayName`이 빠지면 파일·줄 번호와 메서드명을 출력한다. 클래스에 붙인 `@DisplayName`은 메서드 검사에 포함되지 않는다.

저장소 루트에서 같은 검사를 직접 실행할 수 있다.

```sh
java springboot-java/scripts/CheckJavaConventions.java springboot-java
```
