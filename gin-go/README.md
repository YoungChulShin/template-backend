# Go 백엔드 템플릿

[회원 서비스](member-service/README.md)와 [상품·주문 서비스](commerce-service/README.md)를 공통 스펙으로 구현한다. 두 서비스를 따로 빌드할 수 있고 각자 지정된 MySQL DB를 쓴다. Redis는 상품·주문 서비스가 사용한다.

## 두 서비스를 함께 실행

저장소 루트에서 Java와 공유하는 인프라를 한 번 띄운 뒤 Go 앱을 실행한다.

```sh
docker compose -f infra/compose.yaml up -d --wait
docker compose -f gin-go/compose.yaml up -d --build
```

회원은 `127.0.0.1:8080`, 상품·주문은 `127.0.0.1:28082`에서 시작한다. 포트가 사용 중이면 `MEMBER_HTTP_PORT`와 `COMMERCE_HTTP_PORT`를 바꾼다. Java와 Go가 사용하는 DB와 데이터를 유지하며 앱을 바꾸는 절차는 [공용 인프라 안내](../infra/README.md)에 있다.

두 HTTP 서비스의 `/openapi.yaml`에서 각 API 명세를 받는다. 각 앱 컨테이너는 CPU 2개와 메모리 1GiB로 실행되며, 중지할 때 최대 45초를 기다린다.

## 공통 테스트

`api-tests` 폴더에서 실제 HTTP 포트를 넘겨 Bruno 시나리오를 실행한다.

```sh
npx @usebruno/cli@4.4.0 run scenarios -r --env-var memberUrl=http://127.0.0.1:8080 --env-var commerceUrl=http://127.0.0.1:28082
```

부하 테스트용으로 고유한 프로젝트와 네트워크를 정하고, 빈 DB와 별도 호스트 포트로 인프라를 띄운다. 저장소 루트에서 이 예를 실행한다.

```sh
export COMPOSE_PROJECT_NAME=gin-go-bench
export SHARED_INFRA_NETWORK=gin-go-bench-infra
export MYSQL_PORT=23306 REDIS_PORT=26379 MEMBER_HTTP_PORT=28080 COMMERCE_HTTP_PORT=28083
docker compose -p gin-go-bench-infra -f infra/compose.yaml up -d --wait
docker compose -f gin-go/compose.yaml build
LOAD_INFRA_PROJECT=gin-go-bench-infra node load-tests/run.mjs gin-go
```

[공통 부하 테스트 안내](../load-tests/README.md) · [Go 부하 테스트 결과](../load-tests/results/gin-go.md) · [회원 체크리스트](docs/spec-checklist.md) · [상품·주문 체크리스트](docs/commerce-spec-checklist.md)

기존 Go 부하 결과는 회원과 상품·주문 MySQL을 별도 컨테이너로 실행한 시점의 기록이다. 공용 인프라 설정의 결과와 조건을 구분한다.
