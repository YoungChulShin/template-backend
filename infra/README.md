# 공용 로컬 인프라

Java, Go, Rust가 MySQL 8.4의 `member`, `commerce` 두 DB와 Redis 8의 논리 DB 0을 사용한다. 같은 데이터를 확인하면서 구현을 바꾸려면 인프라는 계속 실행하고 앱만 바꾼다.

## 시작

저장소 루트에서 공용 인프라를 띄운다.

```sh
docker compose -f infra/compose.yaml up -d --wait
```

MySQL이 시작할 때 [공용 초기화 SQL](mysql/init.sql)로 빈 테이블과 로컬 계정을 만든다. 환경 변수 `MYSQL_PORT`, `REDIS_PORT`를 바꿀 수 있다. 기본 호스트 포트는 13306, 16379다.

MySQL과 Redis의 데이터 디렉터리는 메모리에 둔다. 인프라 컨테이너를 내리거나 재시작하면 데이터가 초기화된다. 이미 실행 중인 컨테이너에 `up`을 다시 실행할 때는 현재 데이터를 계속 쓴다. 앱만 내렸다 올릴 때도 데이터는 유지된다.

## 앱 교체

Go 이미지로 실행할 때는 다음 명령을 쓴다.

```sh
docker compose -f gin-go/compose.yaml up -d --build
```

Java로 바꿀 때는 Go 앱을 내린 뒤 Java 앱을 띄운다. Java는 해당 구현의 기존 이미지를 사용한다.

```sh
docker compose -f gin-go/compose.yaml down
docker compose -f springboot-java/compose.yaml up -d
```

| 구현 | 회원 HTTP | 상품·주문 HTTP |
|---|---|---|
| Go | `127.0.0.1:8080` | `127.0.0.1:28082` |
| Java | `127.0.0.1:18081` | `127.0.0.1:18082` |
| Rust | `127.0.0.1:38080` | `127.0.0.1:38082` |

Rust를 실행하려면 `docker compose -f axum-rust/compose.yaml up -d --build`를 사용한다.

앱 Compose는 공용 스키마에 바로 연결한다. 호스트에서 직접 실행할 때는 Go에 `DB_RUN_MIGRATIONS=false`, Java에 `SPRING_FLYWAY_ENABLED=false`를 지정한다. Java 상품·주문 앱의 JDBC 주소는 `jdbc:mysql://127.0.0.1:13306/commerce`다. 포트를 바꿨으면 각 앱의 로컬 접속 주소도 바꾼다.

별도 인프라가 필요한 테스트는 고유한 Compose 프로젝트 이름, `SHARED_INFRA_NETWORK`, 호스트 포트를 지정한다. 연결하는 앱에도 같은 네트워크 이름을 전달한다. 자동 통합 테스트는 각 구현의 마이그레이션을 적용하는 자체 컨테이너를 사용한다.
