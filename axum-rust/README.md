# Axum · Rust

회원과 상품·주문 서비스를 [공통 스펙](../docs/README.md)으로 구현한다.

## 로컬 실행

저장소 루트에서 공용 MySQL·Redis와 앱을 시작한다.

```sh
docker compose -f infra/compose.yaml up -d --wait
docker compose -f axum-rust/compose.yaml up -d --build
```

| 서비스 | 기본 주소 | API 명세 |
|---|---|---|
| 회원 | http://127.0.0.1:38080 | http://127.0.0.1:38080/openapi.yaml |
| 상품·주문 | http://127.0.0.1:38082 | http://127.0.0.1:38082/openapi.yaml |

호스트 포트는 `MEMBER_PORT`와 `COMMERCE_PORT`로 바꾼다. 앱만 내릴 때는 `docker compose -f axum-rust/compose.yaml down`을 실행한다. 공용 DB는 앱을 바꿀 때 유지되며 인프라 컨테이너를 재시작하면 초기화된다. [공용 인프라](../infra/README.md)

## 단독 실행

`axum-rust/`에서 `cargo build --locked -p member-service` 또는 `cargo build --locked -p commerce-service`로 빌드한다. 호스트에서 실행할 때 기본 리슨 주소는 `0.0.0.0:8080`이고, 두 서비스를 함께 구동할 때는 `HTTP_ADDR`로 서로 다른 포트를 지정한다. 공용 MySQL·Redis의 기본 포트는 13306과 16379다.

| 환경 변수 | 역할 |
|---|---|
| `HTTP_ADDR` | 서비스가 열 주소와 포트 |
| `DB_WRITER_URL` | 쓰기 MySQL 연결 주소 |
| `DB_READER_URL` | 조회 MySQL 연결 주소. 비어 있으면 쓰기 주소로 별도 읽기 전용 풀을 연다 |
| `DB_RUN_MIGRATIONS` | 빈 DB에서 독립 실행할 때 `true`로 지정한다. 공용 스키마 사용 시 기본값은 `false`다 |
| `MEMBER_BASE_URL` | 상품·주문 서비스가 회원을 조회할 HTTP 주소 |
| `REDIS_URL` | 상품·주문 서비스가 이용할 Redis 주소 |

## 검사

```sh
cd axum-rust
cargo fmt --all -- --check
cargo build --locked --workspace
cargo clippy --locked --workspace --all-targets -- -D warnings
cargo test --locked --workspace
python3 scripts/check_dependencies.py
```

통합 테스트는 Testcontainers로 테스트용 MySQL과 Redis를 시작한다. Colima의 Docker를 찾지 못하면 `DOCKER_HOST=unix://$HOME/.colima/default/docker.sock`과 `TESTCONTAINERS_HOST_OVERRIDE=127.0.0.1`을 지정한다.

두 앱을 띄운 상태에서 [공통 Bruno 시나리오](../api-tests/README.md)를 실행한다. 다음 명령은 `api-tests/`에서 실행한다.

```sh
npx @usebruno/cli@4.4.0 run scenarios -r --env local --env-var memberUrl=http://127.0.0.1:38080 --env-var commerceUrl=http://127.0.0.1:38082
```

부하 테스트는 저장소 루트에서 `node load-tests/run.mjs axum-rust`로 실행한다. 성능 비교에서는 구현마다 새로 시작한 측정 전용 MySQL·Redis를 쓴다. [부하 테스트](../load-tests/README.md)
