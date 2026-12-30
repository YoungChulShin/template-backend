# Rust 구현 기준

[공통 스펙](../../docs/README.md)이 API와 저장 방식의 기준이다. 이 문서는 Rust에서 그 동작을 구현하는 방법을 정리한다.

## 도구

| 용도 | 도구 |
|---|---|
| 도구 체인과 빌드 | Rust stable, Cargo |
| HTTP 서버와 비동기 실행 | Axum, Tokio |
| JSON | Serde. 중복 키, 대소문자, 숫자 표기와 자릿수는 공통 API 규칙대로 검증한다 |
| MySQL | SQLx. 조회와 변경 연결을 분리하고 독립 실행에는 SQL 마이그레이션을 적용한다 |
| 로그 | tracing과 tracing-subscriber. 스펙이 정한 JSON 필드와 개인정보 가리기를 검증한다 |
| 통합 테스트 | Rust용 Testcontainers와 실제 HTTP 요청 |

의존성 버전은 첫 빌드에서 공식 문서와 실제 호환성을 확인해 고정한다. 상품·주문의 HTTP 클라이언트와 Redis 클라이언트는 해당 단계에서 필요한 동작을 확인한 뒤 정한다. [Axum](https://docs.rs/axum/latest/axum/) · [SQLx 마이그레이션](https://docs.rs/sqlx/latest/sqlx/migrate/index.html) · [tracing-subscriber](https://docs.rs/tracing-subscriber/latest/tracing_subscriber/fmt/index.html) · [Testcontainers](https://docs.rs/testcontainers/latest/testcontainers/)

## 구조와 의존 방향

- `axum-rust/`에 Cargo 워크스페이스를 두고 `member-service`와 `commerce-service`를 독립적으로 빌드하고 실행한다. [Cargo 워크스페이스](https://doc.rust-lang.org/cargo/reference/workspaces.html)
- 도메인과 업무 처리 코드를 서비스별 Cargo 패키지로 분리해 의존 방향을 검사한다. 도메인은 업무 규칙을, 업무 처리는 유스케이스와 외부 연동에 필요한 trait를 맡는다.
- HTTP·DB·Redis 어댑터는 업무 처리 코드가 정의한 경계를 사용하고 서로 직접 참조하지 않는다. 실행 파일에서 설정을 읽고 어댑터와 유스케이스를 연결한다. Cargo 의존 목록도 확인해 역방향 참조를 추가하면 검사가 실패하는지 검증한다.
- 두 서비스에 같은 필요가 생긴 코드만 공통으로 묶는다. 실제로 쓰이는 경계에만 trait를 둔다.

### 모듈과 파일

- 기능이나 역할별로 모듈을 정한다. 예를 들어 상품과 주문은 각각 `product.rs`와 `order.rs`에 둔다. 함께 바뀌고 같이 읽어야 하는 타입과 규칙은 같은 파일에 둔다. `OrderItem`은 주문을 거쳐 다뤄지므로 `Order`와 같이 둔다.
- 서로 다른 이유로 바뀌는 코드는 별도 모듈로 옮긴다. 금액 계산, 도메인 규칙, 외부 연동에 필요한 trait, 업무 처리 순서는 각각 찾을 수 있게 둔다. 이미 경계가 분명한 작은 파일은 그대로 쓰고, 파일 수나 줄 수의 목표는 두지 않는다.
- 모듈을 분리할 때 `lib.rs`에는 모듈 선언과 바깥에서 쓸 항목을 정리한다. 서비스의 `main.rs`는 설정과 조립에 집중한다. 기존 호출자가 쓰는 경로는 필요하면 `pub use`로 유지하고, 모듈 사이에서만 쓰는 항목은 필요한 범위까지만 공개한다.
- 단위 테스트는 검증하는 규칙이나 동작 가까이에 둔다. 어댑터를 하위 모듈로 나눌 때도 같은 의존 방향 검사를 적용한다.

## 실행

- 공용 로컬 Compose에서는 기존 `member`, `commerce` DB와 Redis DB 0에 연결한다. 독립 실행에서는 writer 연결로 마이그레이션을 적용한다.
- DATA-5는 HTTP가 제때 503으로 끝나는지와 MySQL에 실행 중인 쿼리가 남는지를 함께 확인한다. 테이블 잠금, 풀 고갈, DB 장애 후 회복을 실제 DB에서 테스트한다.
- 배포 이미지는 release 빌드를 사용한다. 서비스마다 CPU 2개·메모리 1GB로 실행하고 컨테이너 안에서 8080 포트를 사용한다.
- API 문서는 공통 OpenAPI 파일을 제공하고, 실제 응답을 해당 스키마와 비교한다.
