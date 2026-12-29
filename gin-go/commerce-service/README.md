# Go 상품·주문 서비스

상품 관리·조회, 주문 접수·조회·취소·배송, 주문 알림을 제공한다. 주문자 확인은 회원 서비스 HTTP API로 한다. 알림 발송은 로그로 확인하는 모형이다.

## 독립 실행

저장소 루트에서 `docker compose -f infra/compose.yaml up -d --wait`로 공용 인프라를 띄운다. 이 폴더에서 Go 1.27.1 이상으로 실행한다.

```sh
DB_RUN_MIGRATIONS=false HTTP_ADDR=:28082 go run ./cmd/server
```

DB 연결에 실패하면 서버가 시작되지 않는다. 회원 서비스나 Redis가 없을 때도 시작과 상품 조회가 가능하다. 주문 접수에는 두 서비스가 모두 필요하다. 컨테이너로 두 서비스를 함께 실행하는 방법은 [Go 실행 안내](../README.md)에 있다.

- `GET /openapi.yaml`에서 [공통 API 명세](../../docs/api/commerce.yaml)를 받는다. 공통 파일을 바꾼 뒤 `go generate ./internal/adapter/web`으로 내장 사본을 갱신한다.
- `/actuator/health/liveness`와 `/actuator/health/readiness`는 DB 장애에도 200을 반환한다. `/actuator/health`는 DB에 연결할 수 없으면 503을 반환한다.
- 상품 상세는 Redis, 정상 회원 조회 결과는 서버 메모리에 기본 1분 저장한다. 운영의 중복 요청 키는 Redis 메모리가 가득 차도 지워지지 않도록 관리한다.

## 환경 변수

[회원 서비스](../member-service/README.md)와 같은 HTTP·DB 연결 제한, 요청 제한, 로그 설정을 사용한다. 상품·주문 서비스는 DB 이름과 사용자는 `commerce`, 로컬 비밀번호는 `commerce-local`이며 MySQL 포트는 공용 포트 13306이다. 개인정보 가리기 목록은 기본값이 빈 값이다.

| 환경 변수 | 기본값 |
|---|---|
| `REDIS_ADDR`, `REDIS_PASSWORD`, `REDIS_DB` | `127.0.0.1:16379`, 빈 값, 0 |
| `REDIS_CONNECT_TIMEOUT`, `REDIS_COMMAND_TIMEOUT` | `500ms`, `300ms` |
| `PRODUCT_CACHE_TTL`, `ORDER_KEY_TTL` | 각각 `1m` |
| `MEMBER_URL` | `http://127.0.0.1:8080` |
| `MEMBER_CONNECT_TIMEOUT`, `MEMBER_RESPONSE_TIMEOUT` | `1s`, `3s` |
| `MEMBER_RETRIES`, `MEMBER_RETRY_WAIT`, `MEMBER_MAX_CALLS` | 1회, `100ms`, 50개 |
| `MEMBER_CACHE_TTL`, `MEMBER_CACHE_SIZE` | `1m`, 10,000개 |
| `MEMBER_BREAKER_WINDOW`, `MEMBER_BREAKER_MINIMUM`, `MEMBER_BREAKER_RATIO` | 20회, 10회, 0.5 |
| `MEMBER_BREAKER_SLOW`, `MEMBER_BREAKER_OPEN`, `MEMBER_BREAKER_PROBES` | `2s`, `10s`, 3회 |
| `NOTIFICATION_LIMIT`, `NOTIFICATION_SHUTDOWN_TIMEOUT` | 100개, `10s` |

## 검사

```sh
go build ./...
go vet ./...
golangci-lint run
go test -race ./...
```

통합 테스트는 testcontainers-go로 실제 MySQL 8.4와 Redis 8을 띄우고 HTTP로 확인한다. 회원 연동은 테스트용 HTTP 서버로 확인한다. Colima 환경 변수는 [Go 작업 규칙](../AGENTS.md)에 있다.
