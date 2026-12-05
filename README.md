# template-backend

## 개요

이 저장소는 백엔드 템플릿을 여러 언어·프레임워크로 구현한다. 모든 구현은 [도메인 정의](docs/domain.md)의 샘플 도메인을 똑같이 구현해, 스택 간 비교와 재사용이 가능하도록 한다.

샘플 도메인은 **상품·주문**이다. 선정 이유는 다음과 같다.

- 누구나 설명 없이 이해할 수 있다.
- 도메인이 3개(회원, 상품, 주문)로 작다.
- 실무 백엔드에서 반복되는 문제를 자연스럽게 담는다.
  - DB 저장
  - 하위 엔티티를 가진 애그리거트 (주문 ─< 주문항목)
  - 상태 전이 (주문 생명주기)
  - 동시성 (재고 차감)
  - 외부 연동 (알림톡·문자 발송, dummy 구현)

용어는 [용어사전](docs/glossary.md)을 따른다.

### 범위 밖

- 결제
- 배송 추적, 배송 업체 연동
- 장바구니, 쿠폰, 할인
- 부분 취소, 반품
- 관리자 권한 구분
- 로그인과 인증

## HTTP API 명세 관리

HTTP API를 추가하거나 외부에 공개되는 계약을 변경할 때는 구현과 같은 변경에 `docs/api/`의 서비스별 OpenAPI 명세를 함께 갱신한다. 경로와 HTTP 메서드, 요청 필드와 검증 조건, 응답 상태와 본문, 오류 코드와 예시를 실제 동작에 맞춘다.

같은 서비스의 OpenAPI 명세는 모든 언어와 프레임워크에서 공유한다. 회원 서비스의 API를 추가하거나 변경할 때는 [`docs/api/member-service.openapi.yaml`](docs/api/member-service.openapi.yaml)을 갱신한다.

## Java/Spring Boot 구현

공통 도메인 요구사항을 충족하는 상용 수준의 백엔드 서버를 구현한다. 구현 폴더를 복사하면 독립 프로젝트로 빌드하고 실행할 수 있다.

Java/Spring Boot 코드를 구현하거나 변경할 때는 [아키텍처](springboot-java/docs/architecture.md)를 참고해 서비스 경계, 모듈 의존성, 트랜잭션 범위를 따른다.
Java 코드 작성 시에는 [코딩 규칙](springboot-java/docs/coding-conventions.md)을 따른다.

## 문서

- [도메인 정의](docs/domain.md): 도메인별 정의·속성·동작, 유스케이스
- [용어사전](docs/glossary.md)
- [회원 서비스 OpenAPI 명세](docs/api/member-service.openapi.yaml) — 모든 구현에서 공유하는 회원 가입 HTTP 계약
- [Java/Spring Boot 기술 스택](springboot-java/docs/tech-stack.md)
