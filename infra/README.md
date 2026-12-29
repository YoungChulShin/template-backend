# 공용 로컬 인프라

Go와 Java가 MySQL 8.4 컨테이너 하나와 Redis 8 컨테이너 하나를 공유한다. 저장소 루트에서 인프라를 먼저 띄운다.

```sh
docker compose -f infra/compose.yaml up -d --wait
```

| 구현 | 회원 MySQL DB | 상품·주문 MySQL DB | Redis 논리 DB |
|---|---|---|---|
| Java | `member` | `commerce` | 0 |
| Go | `member_go` | `commerce_go` | 1 |

빈 MySQL 볼륨으로 처음 시작할 때 네 DB와 전용 계정을 만든다. 각 구현이 자기 DB에 마이그레이션을 적용한다. Redis는 로컬 테스트용이므로 재시작하면 저장된 값이 초기화된다.

기존 서비스별 Compose 대신 위 명령을 사용한다. 공용 Compose는 기존 구현별 볼륨의 데이터를 가져오지 않는다. 기존에 실행 중인 인프라와 나란히 띄울 때는 `MYSQL_PORT`와 `REDIS_PORT`로 호스트 포트를 바꾼다. 기본값은 MySQL 13306, Redis 16379다.

## 앱 실행

Go 이미지는 Compose로 빌드한다. Java는 해당 구현의 기존 이미지를 사용한다.

```sh
docker compose -f gin-go/compose.yaml up -d --build
docker compose -f springboot-java/compose.yaml up -d
```

| 구현 | 회원 HTTP | 상품·주문 HTTP |
|---|---|---|
| Go | `127.0.0.1:8080` | `127.0.0.1:28082` |
| Java | `127.0.0.1:18081` | `127.0.0.1:18082` |

호스트에서 Java 상품·주문 앱을 직접 실행하는 경우, JDBC 주소를 `SPRING_DATASOURCE_WRITER_URL=jdbc:mysql://127.0.0.1:13306/commerce`로 지정한다. 호스트 포트를 바꿨다면 Go의 `DB_WRITER_ADDR`와 `REDIS_ADDR`, Java의 JDBC 주소와 `SPRING_DATA_REDIS_PORT`에도 해당 포트를 지정한다. Compose로 띄운 앱은 컨테이너 내부 포트로 연결한다.

별도 인프라가 필요한 테스트에서는 고유한 Compose 프로젝트 이름, `SHARED_INFRA_NETWORK`, 호스트 포트를 지정한다. 연결하는 앱에도 같은 네트워크 이름을 전달한다. 각 구현의 자동 통합 테스트는 자체 컨테이너를 띄운다.
