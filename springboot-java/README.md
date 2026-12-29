> 로컬 MySQL·Redis 실행 절차는 [공용 인프라 안내](../infra/README.md)를 따른다. 아래의 서비스별 인프라 실행 예시는 공용 Compose 명령으로 대체되었다.

# Spring Boot · Java

IntelliJ IDEA에서 이 디렉터리를 Gradle 프로젝트로 열면 `member-service`와 `commerce-service`가 한 프로젝트에 표시된다. 개별 서비스가 같은 창에 이미 연결돼 있으면 기존 Gradle 연결을 해제하고 이 디렉터리를 연결한다.

```sh
sdk env install
sdk env
./gradlew projects
./gradlew clean build
```

빌드에는 Docker가 필요한 통합 테스트가 포함된다. 실행 JAR만 필요하면 해당 서비스의 태스크를 지정한다.

```sh
./gradlew :member-service:bootstrap:bootstrap-api:bootJar
./gradlew :commerce-service:bootstrap:bootstrap-api:bootJar
```

## 컨테이너로 실행하기

두 서비스를 이미지로 만들어 CPU 2개, 메모리 1GB로 제한해 실행한다. `Dockerfile` 없이 Jib이 이미지를 만든다. DB와 Redis는 각 서비스의 Compose로 먼저 띄운다.

```sh
(cd member-service && docker compose up --wait)
(cd commerce-service && docker compose up --wait)
./gradlew jibDockerBuild
docker compose up -d
```

회원 서비스는 `http://127.0.0.1:18081`, 상품·주문 서비스는 `http://127.0.0.1:18082`다. 제한은 `CONTAINER_CPUS`, `CONTAINER_MEMORY`로, 포트는 `MEMBER_SERVICE_PORT`, `COMMERCE_SERVICE_PORT`로 바꾼다. `docker` 명령을 찾지 못해 이미지를 만들지 못하면 `./gradlew --stop`을 실행하고 다시 시도한다.

## 문서

- [회원 서비스](member-service/)의 README에서 독립 빌드, 로컬 실행, Swagger UI와 Redoc 사용법을 확인할 수 있다.
- [상품·주문 서비스](commerce-service/)의 README에서 독립 빌드와 로컬 실행 방법을 확인할 수 있다.
- 구현하거나 변경할 때는 [아키텍처](docs/architecture.md)의 서비스 경계, 모듈 의존성, 트랜잭션 범위를 따르고 [기술 스택](docs/tech-stack.md)을 참고한다.
- 기준이 되는 스펙은 [docs](../docs/README.md)에 있다. 항목별로 지켰는지는 [스펙 체크리스트](docs/spec-checklist.md)에 기록한다.
- 코드와 테스트에는 [코딩 규칙](docs/coding-conventions.md)과 [테스트 작성 규칙](docs/testing-conventions.md)을 적용한다. HTTP API를 추가하거나 계약을 변경할 때는 [HTTP API 문서화 규칙](docs/coding-conventions.md#http-api-문서화)을 함께 적용한다.
