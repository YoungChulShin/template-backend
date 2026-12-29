> 로컬 MySQL·Redis 실행 절차는 [공용 인프라 안내](../../infra/README.md)를 따른다. 아래의 서비스별 인프라 실행 예시는 공용 Compose 명령으로 대체되었다.

# 회원 서비스

Spring Boot와 MySQL로 회원 가입과 조회 API를 제공한다. 이 디렉터리를 복사한 뒤 루트에서 아래 명령을 실행하면 독립적으로 빌드하고 실행할 수 있다.

## 준비 및 빌드

SDKMAN!, Docker와 Docker Compose, 가입 요청을 보낼 `curl`이 필요하다. Docker를 먼저 실행한다.

```sh
sdk env install
sdk env
./gradlew clean build
```

빌드에는 Spotless, 단위 테스트, ArchUnit, MySQL 통합 테스트가 포함된다. 통합 테스트는 Testcontainers가 띄운 MySQL을 사용한다.

Colima에서 Testcontainers가 Docker를 찾지 못하면 아래 환경 변수를 설정하고 다시 빌드한다.

```sh
export DOCKER_HOST="$(docker context inspect colima --format '{{.Endpoints.docker.Host}}')"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
./gradlew clean build
```

## 로컬 실행

Compose로 MySQL을 띄우고 준비될 때까지 기다린다.

```sh
docker compose up --wait mysql
```

MySQL은 기본으로 `127.0.0.1:13306`에서 연결할 수 있다. 포트가 이미 사용 중이면 Compose를 시작하기 전에 `MEMBER_MYSQL_PORT`를 다른 값으로 설정하고, 애플리케이션을 시작하는 터미널에도 같은 값을 설정한다. `application.yml`의 기본 접속 정보가 이 MySQL을 가리킨다.

```sh
export SPRING_PROFILES_ACTIVE=local
java -jar bootstrap/bootstrap-api/build/libs/bootstrap-api.jar
```

다른 환경에서는 `SPRING_DATASOURCE_WRITER_URL`, `SPRING_DATASOURCE_WRITER_USERNAME`, `SPRING_DATASOURCE_WRITER_PASSWORD` 환경 변수로 접속 정보를 바꾼다. 읽기 전용 DB가 따로 있으면 `WRITER`를 `READER`로 바꾼 환경 변수도 설정한다. 설정하지 않으면 writer에 연결한다.

Flyway가 시작할 때 테이블을 준비한다. HTTP 포트 기본값은 `8080`이다. 포트가 사용 중이면 애플리케이션을 시작하기 전에 `export SERVER_PORT=18081`처럼 설정하고, 요청을 보내는 터미널에도 같은 값을 설정한다.

## 회원 가입 확인

애플리케이션이 시작되면 다른 터미널에서 가입 요청을 보낸다.

```sh
curl -i "http://127.0.0.1:${SERVER_PORT:-8080}/api/v1/members" \
  -H 'Content-Type: application/json' \
  -d '{"name":"김회원","phoneNumber":"010-1234-5678","gender":"FEMALE"}'
```

첫 요청은 `201 Created`와 발급된 회원 ID를 반환한다. 애플리케이션을 `Ctrl+C`로 종료한 뒤 같은 DB에 연결해 다시 실행하고 같은 요청을 보내면 `409 Conflict`와 `DUPLICATE_PHONE_NUMBER`를 반환한다.

작업을 마치면 애플리케이션을 종료하고 `docker compose down`으로 MySQL을 내린다. 가입 데이터는 Compose의 `mysql-data` 볼륨에 남는다. [Docker Compose 종료 옵션](https://docs.docker.com/reference/cli/docker/compose/down/)

## API 문서

실행 중인 서비스에서 `/swagger-ui.html`과 `/v3/api-docs`를 열 수 있다. 외부 공유용 Redoc HTML을 생성하려면 Node.js와 npm이 설치된 환경에서 아래 명령을 실행한다. 결과는 `build/api-docs/index.html`에 저장된다.

```sh
./gradlew generateApiDocs -PapiDocsBaseUrl="http://127.0.0.1:${SERVER_PORT:-8080}"
```
