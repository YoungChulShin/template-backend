> 로컬 MySQL·Redis 실행 절차는 [공용 인프라 안내](../../infra/README.md)를 따른다. 아래의 서비스별 인프라 실행 예시는 공용 Compose 명령으로 대체되었다.

# 상품·주문 서비스

이 디렉터리에서 Java 25를 설정하고 서비스를 빌드한다. SDKMAN!, Docker와 Docker Compose가 필요하다. 빌드의 MySQL과 Redis 테스트는 Testcontainers로 실행한다.

```sh
sdk env install
sdk env
./gradlew clean build
```

로컬 MySQL, Redis와 HTTP 서버를 실행한다. 아래 명령은 기본 MySQL 포트 `13307`, Redis 포트 `16379`와 HTTP 포트 `18082`를 사용한다.

```sh
docker compose up --wait
export SPRING_PROFILES_ACTIVE=local
java -jar bootstrap/bootstrap-api/build/libs/bootstrap-api.jar --server.port=18082
```

`application.yml`의 기본 접속 정보가 Compose의 MySQL과 Redis를 가리킨다. 포트를 바꾸려면 Compose와 서버를 시작하기 전에 `COMMERCE_MYSQL_PORT`, `COMMERCE_REDIS_PORT`를 설정한다. 다른 환경에서는 다음 환경 변수로 접속 정보를 바꾼다.

- `SPRING_DATASOURCE_WRITER_URL`, `SPRING_DATASOURCE_WRITER_USERNAME`, `SPRING_DATASOURCE_WRITER_PASSWORD`
- `SPRING_DATASOURCE_READER_URL`, `SPRING_DATASOURCE_READER_USERNAME`, `SPRING_DATASOURCE_READER_PASSWORD`. 설정하지 않으면 writer에 연결한다.
- `SPRING_DATA_REDIS_HOST`, `SPRING_DATA_REDIS_PORT`

서버가 시작되면 상품을 등록할 수 있다. 성공 응답은 `201`과 상품 ID를 반환한다.

```sh
curl -i http://127.0.0.1:18082/api/v1/admin/products \
  -H 'Content-Type: application/json' \
  -d '{"name":"텀블러","price":12500.50,"stockQuantity":20}'
```

Swagger UI는 `http://127.0.0.1:18082/swagger-ui.html`에서 확인한다. 종료할 때는 서버를 중지한 뒤 `docker compose down`을 실행한다.

주문 유스케이스는 회원 서비스의 기본 주소 `http://127.0.0.1:8080`에서 주문자를 조회한다. 회원 서비스를 다른 주소에서 실행할 때는 `COMMERCE_MEMBER_SERVICE_BASE_URL`을 설정한다.

### 외부 공유용 API 문서

서비스를 실행한 상태에서 Node.js와 npm이 설치된 터미널에서 `./gradlew generateApiDocs`를 실행한다. 생성 결과는 `build/api-docs/index.html`에 저장된다. 서비스가 다른 주소에서 실행 중이면 `-PapiDocsBaseUrl=http://127.0.0.1:8081`처럼 지정한다.
