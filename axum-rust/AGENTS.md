# Rust 구현 작업 규칙

- [공통 스펙](../docs/README.md)을 적힌 순서로 읽는다. 기존 언어 구현의 코드를 기준으로 삼지 않는다.
- [설계](docs/architecture.md)와 [진행표](docs/plan.md)를 읽고 마지막 완료 지점에서 이어간다.
- 파일은 기능이나 역할별로 나눈다. 함께 읽는 타입과 규칙은 모아 두고, 세부 기준은 [모듈과 파일](docs/architecture.md#모듈과-파일)을 따른다.
- 스펙에 없거나 문서끼리 다르면 해당 동작의 구현을 멈추고 사용자에게 확인한다. 결정되면 공통 스펙을 먼저 고친다.
- 라이브러리 버전과 동작은 공식 문서와 실제 코드로 확인한다. 함께 빌드해 확인한 버전을 도구 설정과 Cargo.lock에 남긴다.
- 작업은 단계별로 구현, 검사, 리뷰 순서로 진행한다. 바뀐 점, 실행한 검사와 결과, 실패하거나 건너뛴 검사를 보고한다. 주석이 필요하면 한국어로 작성한다.
- 커밋, 푸시, 머지는 사용자가 요청할 때만 한다. 커밋은 루트 AGENTS.md를 확인하고 `type: 한국어 요약` 다음에 빈 줄과 `- 상세 내용`을 쓴다.
- `api-tests/environments/local.yml`과 `.docs/`는 사용자의 로컬 파일이다. 이미 실행 중인 앱과 인프라는 허락 없이 멈추거나 지우지 않는다. 충돌하면 테스트 전용 포트와 프로젝트 이름을 쓴다.
- 프로젝트 정보와 개인정보는 외부 서비스로 보내지 않는다.

## 검사

Cargo 워크스페이스가 생긴 뒤 `axum-rust/`에서 아래 명령을 실행한다.

```sh
cargo fmt --all -- --check
cargo build --locked --workspace
cargo clippy --locked --workspace --all-targets -- -D warnings
cargo test --locked --workspace
python3 scripts/check_dependencies.py
```

통합 테스트는 Colima에서 실행하는 실제 HTTP 서버와 MySQL 8.4를 사용한다. 상품·주문 서비스는 Redis 8과 테스트용 회원 HTTP 서버도 사용한다. Docker를 찾지 못하면 Rust용 Testcontainers 문서와 Colima 소켓 위치를 확인하고 `DOCKER_HOST`를 지정한다. 공통 시나리오와 부하 테스트 실행법은 [API 테스트](../api-tests/README.md)와 [부하 테스트](../load-tests/README.md)를 따른다.
