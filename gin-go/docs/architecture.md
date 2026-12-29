# Go 구현 기준

공통 [스펙](../../docs/README.md)을 Go로 구현하는 방법을 정한다. 지켜야 할 동작은 스펙에만 적고, 여기에는 도구와 구조, 코드 규칙만 적는다.

## 도구

| 용도 | 도구 | 이유 |
|---|---|---|
| 언어 | Go 1.27 | 엄격한 `encoding/json/v2`를 기본으로 쓸 수 있다 |
| 웹 | Gin | Go에서 가장 많이 쓰는 프레임워크다 |
| DB | GORM, `go-sql-driver/mysql` | Go에서 가장 많이 쓰는 ORM이다. lazy loading이 없어 모르는 사이에 쿼리가 나가지 않는다 |
| 마이그레이션 | goose | SQL 파일을 실행 파일에 넣어 서버가 시작할 때 적용한다. GORM의 `AutoMigrate`는 쓰지 않는다 |
| 입력 검증 | `go-playground/validator` | Gin이 쓰는 검증 도구다. 필수 값, 범위, 개수를 검사한다 |
| 금액 | `shopspring/decimal` | 부동소수점을 쓰지 않는다 |
| 설정 | `caarlos0/env` | 환경 변수만 읽으면 되므로 설정 파일을 두지 않는다 |
| 로그 | `log/slog` | JSON 로그를 기본으로 지원한다 |
| 추적 | OpenTelemetry | `traceparent`를 읽고 전달한다. 외부로 내보내지는 않는다 |
| Redis | `go-redis` | 상품·주문 서비스만 쓴다 |
| 메모리 캐시 | `hashicorp/golang-lru`의 `expirable` | 개수와 시간을 함께 제한한다 |
| 테스트 | `testing`, testify, testcontainers-go | 진짜 MySQL과 Redis로 확인한다 |
| 정적 검사 | golangci-lint | `depguard`로 의존 방향도 검사한다 |

회원 HTTP 어댑터에 표준 라이브러리로 재시도와 서킷 브레이커를 구현한다. 최근 호출의 실패율과 느린 호출 비율을 한 묶음의 호출 결과에서 따로 센다. gobreaker와 Failsafe-go의 설정만으로는 EXT-4의 두 비율을 이 방식으로 계산할 수 없다.

## 구조

헥사고날 아키텍처를 따른다. 업무 규칙과 유스케이스는 Gin, GORM, Redis, 다른 서비스의 API를 모르고, 바깥의 도구를 바꿔도 안쪽 코드는 바뀌지 않아야 한다. 경계는 지키되, 전달만 하는 인터페이스나 계층은 만들지 않는다.

서비스마다 Go 모듈을 따로 두어 독립적으로 빌드한다. 로컬 인프라는 저장소의 `infra/compose.yaml`을 사용한다. 공용 인프라가 공통 스키마를 만들고, Go·Java 앱은 같은 DB와 Redis에 연결한다. 독립 실행과 자동 통합 테스트에서는 각 구현의 마이그레이션을 적용한다. 공통 코드는 공유하지 않고 서비스마다 둔다.

```text
gin-go/
├── compose.yaml                 공용 인프라에 연결되는 두 서비스 컨테이너
├── docs/
├── member-service/
│   ├── go.mod
│   ├── Dockerfile
│   ├── cmd/server/              조립, 시작, 종료
│   ├── db/migrations/           goose SQL
│   └── internal/
│       ├── domain/member/       Member, PhoneNumber, 업무 오류
│       ├── app/member/          유스케이스(service.go), 필요한 인터페이스(ports.go)
│       ├── adapter/
│       │   ├── web/             Gin 핸들러, 요청과 응답, 오류 응답
│       │   └── mysql/           저장소 구현, GORM 모델, 트랜잭션
│       └── platform/            설정, 로그, 추적
└── commerce-service/
    └── internal/                domain, app은 product와 order로 나눈다
        └── adapter/             web, mysql, redis, memberhttp, notification
```

### 의존 방향

```text
adapter/web ──> app ──> domain
                 ▲
                 │ app이 정한 인터페이스를 구현
adapter/mysql, redis, memberhttp, notification
```

| 패키지 | 맡는 일 | 참조할 수 있는 것 |
|---|---|---|
| `domain` | 업무 규칙과 업무 오류 | 표준 라이브러리 일부, decimal |
| `app` | 유스케이스, 트랜잭션 범위, 바깥에 필요한 것을 정한 인터페이스 | `domain` |
| `adapter` | HTTP, DB, Redis, 다른 서비스의 API | `app`, `domain`, 자기 도구 |
| `platform` | 업무와 관계없는 설정, 로그, 추적 | 업무 패키지를 참조하지 않는다 |
| `cmd/server` | 모두 조립한다 | 전부 |

- `domain`과 `app`에서는 `net/http`, `database/sql`, Gin, GORM, go-redis를 참조하지 않는다. 어댑터끼리도 서로 참조하지 않는다. `depguard`로 검사하고, 규칙을 어긴 예제 코드로 검사가 실제로 실패하는지 확인한다.
- 계층을 먼저 나누고 그 안에서 도메인별로 나눈다. Java 구현과 순서가 같아 서로 비교하기 쉽다.

### 인터페이스

- **나가는 쪽(저장소, 외부 연동)은 항상 인터페이스로 받는다.** 구현하는 쪽이 아니라 쓰는 쪽인 `app`의 `ports.go`에 두고, 실제로 부르는 메서드만 넣는다. 이름은 `MemberRepository`, `OrderNotifier`처럼 도구가 아니라 역할로 짓는다.
- **들어오는 쪽은 인터페이스를 만들지 않는다.** 핸들러가 `app`의 서비스를 바로 부른다. 구현이 하나뿐이고, 의존 방향은 그대로 안쪽을 향한다.
- 인터페이스에는 `domain`의 타입만 쓴다. GORM 모델이나 HTTP 응답 타입이 나오면 안 된다.
- 의존성 주입 도구를 쓰지 않고 `cmd/server`에서 생성자로 직접 조립한다.

### Java 구현과 비교

| Java | Go |
|---|---|
| `domain` | `domain` |
| `port.in` | 없음. 서비스를 바로 부른다 |
| `service` | `app/{도메인}/service.go` |
| `port.out` | `app/{도메인}/ports.go` |
| `adapter-in-web-api` | `adapter/web` |
| `adapter-out-jdbc` | `adapter/mysql` |
| `bootstrap` | `cmd/server` |
| ArchUnit | `depguard` |

## 코드 규칙

- **오류:** 업무 오류는 코드와 메시지를 가진 값으로 만들고 `errors.Is`, `errors.As`로 구분한다. HTTP 상태로 바꾸는 일은 웹 어댑터 한곳에서 한다. 예상하지 못한 오류는 `%w`로 감싸 올리고 한 번만 로그에 남긴다.
- **JSON:** Gin의 `ShouldBindJSON`을 쓰지 않고 `encoding/json/v2`로 읽는 공통 함수를 쓴다. Gin의 기본 동작은 잘못된 UTF-8과 본문 뒤에 붙은 값을 받아들인다. 읽은 다음 validator를 직접 부른다. 필수 값은 포인터로 받아 빠진 것과 0을 구분한다.
- **검증:** 형식과 범위는 요청 구조체에서, 전각 공백과 금액 자릿수 같은 업무 규칙은 도메인 값을 만들 때 검사한다.
- **트랜잭션:** 유스케이스가 `tx.Write(ctx, func(stores Stores) error)`를 불러 범위를 정한다. 트랜잭션을 `context`에 숨기지 않고, 트랜잭션에 묶인 저장소를 인자로 받는다.
- **writer와 reader:** 연결 풀을 둘로 나눈다. 조회만 하는 유스케이스는 reader 저장소를, 변경하는 유스케이스는 `tx.Write`를 쓴다. reader 주소가 없으면 writer 주소를 쓰되 풀은 따로 둔다.
- **context:** 변경 요청은 클라이언트가 연결을 끊어도 끝내야 하므로, 본문을 모두 읽고 검증한 뒤 `context.WithoutCancel`로 취소를 끊고 제한 시간을 새로 건다.
- **시각:** 서버가 UTC로 정하고 마이크로초 아래를 버린다. DB 연결은 `parseTime=true`, `loc=UTC`로 둔다.

## GORM 규칙

GORM은 오류 없이 엉뚱하게 동작할 때가 있어 다음을 지킨다.

- **수정할 때는 컬럼을 지정한다.** `Updates`에 구조체를 넘기면 0과 빈 문자열은 바꾸지 않는다. 재고 0이나 가격 0원이 저장되지 않으므로 `Select("name", "price", ...)`로 저장할 컬럼을 모두 적는다. 수정 시각은 적지 않아도 채워진다. 있으면 고치고 없으면 새로 넣는 `Save`는 쓰지 않는다.
- **조회 조건은 `Where("status = ?", status)`처럼 쓴다.** 구조체로 넘기면 0인 조건이 빠져 전체를 조회할 수 있다.
- **수정은 바뀐 행 수를 확인한다.** 버전이 달라 바뀐 행이 없어도 오류가 나지 않는다.
- **함께 읽을 하위 항목은 `Preload`로 적는다.** 적지 않으면 오류 없이 빈 목록이 된다. 목록 조회는 `Preload` 대신 필요한 값만 SQL로 집계한다.
- **삭제된 상품은 조건을 직접 적어 뺀다.** GORM의 삭제 기능은 시각 컬럼을 쓰므로 스펙의 `entity_status`와 맞지 않는다.
- **GORM 모델은 `adapter/mysql` 안에만 둔다.** 도메인 타입과 서로 바꾸는 함수를 함께 두어, 도메인이 GORM을 모르게 한다.
- 재고 0, 가격 0원, 버전이 다른 수정은 진짜 MySQL로 테스트한다.

## 제한 시간이 지난 쿼리 멈추기

`context`의 제한 시간이 지나면 Go는 돌아오지만, MySQL에서는 쿼리가 계속 실행되고 잠금도 기다린다. 스펙의 DATA-5를 지키려면 직접 멈춰야 한다. MySQL 어댑터 한곳에서만 다룬다.

1. 연결을 하나 빌려 GORM을 그 연결에 묶고, `CONNECTION_ID()`를 한 번 조회해 둔다.
2. 제한 시간이 지나면 그 연결을 버리고, 별도의 작은 풀에서 `KILL {연결 번호}`를 보낸다. MySQL이 쿼리를 멈추고 트랜잭션을 되돌린다.
3. `KILL`을 보내고 기다리는 시간도 전체 제한 시간(8초)에 포함한다. DB가 완전히 응답하지 않아 `KILL`도 실행할 수 없으면 연결을 끊고 DATA-5의 예외 기준인 최대 20초 안에 응답한다.

- 제한 시간이 지났다고 연결이 버려졌다고 보지 않는다. 쿼리를 보내기 직전에 시간이 지나면 연결이 살아 있을 수 있다. 그대로 풀에 돌려주면 그 연결을 이어 쓴 다른 요청이 끊긴다.
- 커밋을 기다리는 동안에는 드라이버가 제한 시간을 확인하지 않는다. 따로 시간을 재서 멈추고, 저장됐는지 알 수 없는 것으로 처리한다.

## Gin에서 바꾸는 기본 동작

- `gin.New()`로 시작해 추적, 로그, 복구, 동시 요청 제한을 이 순서로 직접 붙인다. 거절한 요청과 없는 주소에도 로그와 `Trace-Id`가 남아야 한다.
- `HandleMethodNotAllowed`를 켜고 `RedirectTrailingSlash`를 끈다. 없는 주소와 지원하지 않는 메서드는 공통 오류 형식으로 응답한다.

## 종료

새 연결을 막고 요청을 최대 30초 기다린 뒤, 알림을 최대 10초 기다리고, 마지막에 DB 연결을 닫는다.
