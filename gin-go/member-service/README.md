# Go 회원 서비스

Gin으로 구현한 회원 가입, 로그인, 조회 API다. 로그인은 가입한 휴대폰 번호로 회원을 조회한다. [공통 API 명세](../../docs/api/member.yaml)와 [Go 체크리스트](../docs/spec-checklist.md)를 따른다.

## 실행

두 실행 방법 모두 Docker Compose를 사용한다. Go 서버를 로컬에서 실행하려면 저장소 루트에서 먼저 공용 인프라를 띄운다.

```sh
docker compose -f infra/compose.yaml up -d --wait
```

Go 1.27.1 이상으로 로컬에서 실행할 때는 이 서비스 폴더에서 `DB_RUN_MIGRATIONS=false go run ./cmd/server`를 실행한다. 컨테이너로 실행할 때는 저장소 루트에서 다음 명령을 쓴다.

```sh
docker compose -f gin-go/compose.yaml up -d --build member-service
```

이미지는 `template-backend/member-service:gin-go`다. HTTP 포트 기본값은 8080이다. 컨테이너의 호스트 포트는 `MEMBER_HTTP_PORT`로 바꿀 수 있다. 공용 인프라가 회원 스키마를 준비한다. 독립 DB에서는 서버가 writer에 마이그레이션을 적용한다.

## API와 상태 확인

- `POST /api/v1/members`로 가입한다.
- `POST /api/v1/members/login`으로 로그인한다.
- `GET /api/v1/members/{memberId}`로 조회한다.
- `GET /openapi.yaml`에서 실행 중인 서비스의 OpenAPI 명세를 받는다.
- `GET /actuator/health/liveness`와 `GET /actuator/health/readiness`는 DB 장애에도 200으로 응답한다. `GET /actuator/health`는 DB에 연결할 수 없으면 503으로 응답한다.

공통 회원 API 명세를 바꾸면 서비스 폴더에서 `go generate ./internal/adapter/web`을 실행해 이미지에 포함되는 명세를 갱신한다.

## 환경 변수

| 환경 변수 | 기본값 |
|---|---|
| `HTTP_ADDR` | `:8080` |
| `DB_WRITER_ADDR`, `DB_READER_ADDR` | writer는 `127.0.0.1:13306`. reader를 생략하면 writer 주소를 쓰고 풀은 따로 유지 |
| `DB_NAME`, `DB_USER`, `DB_PASSWORD` | DB 이름과 사용자 `member`, 로컬 비밀번호 `member-local` |
| `DB_RUN_MIGRATIONS` | `true`. 공용 인프라에 연결할 때는 `false` |
| `DB_WRITER_MAX_OPEN`, `DB_READER_MAX_OPEN` | 각각 10 |
| `DB_CONNECT_TIMEOUT`, `DB_POOL_WAIT`, `DB_QUERY_TIMEOUT` | 각각 `3s` |
| `DB_TRANSACTION_TIMEOUT`, `DB_IO_TIMEOUT` | 각각 `5s`, `10s` |
| `SHUTDOWN_TIMEOUT` | `30s` |
| `MAX_CONCURRENT_REQUESTS`, `MAX_BODY_BYTES` | 500개, 1,048,576바이트 |
| `LOG_BODY_BYTES`, `LOG_BODY_CHARACTERS` | 10,240바이트, 2,000자 |
| `MASKED_FIELDS` | 쉼표로 구분한 `name,phoneNumber` |
| `LOG_TEXT` | `false`. `true`이면 로컬에서 읽기 쉬운 글자로 출력 |

## 검사

```sh
go build ./...
go vet ./...
golangci-lint run
go test -race ./...
```

통합 테스트는 testcontainers-go로 MySQL 8.4를 띄운다. Colima에서 Docker를 찾지 못하면 다음 환경 변수와 함께 실행한다.

```sh
export DOCKER_HOST="unix://$HOME/.colima/default/docker.sock"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
go test -race ./...
```

[API 테스트 폴더](../../api-tests)에서 다음 명령으로 실행 중인 서비스에 회원 요청을 보낸다. 예시는 HTTP 포트가 28081인 경우다.

```sh
npx @usebruno/cli@4.4.0 run api/member --env-var memberUrl=http://127.0.0.1:28081
```
