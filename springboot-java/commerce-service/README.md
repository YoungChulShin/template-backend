# 상품·주문 서비스

이 디렉터리에서 Java 25를 설정하고 서비스를 빌드한다. SDKMAN!, Docker와 Docker Compose가 필요하다. 빌드의 MySQL 테스트는 Testcontainers로 실행한다.

```sh
sdk env install
sdk env
./gradlew clean build
```

로컬 MySQL과 HTTP 서버를 실행한다. 아래 명령은 기본 MySQL 포트 `13307`과 HTTP 포트 `18082`를 사용한다.

```sh
docker compose up --wait mysql
export SPRING_DATASOURCE_URL="jdbc:mysql://127.0.0.1:${COMMERCE_MYSQL_PORT:-13307}/commerce"
export SPRING_DATASOURCE_USERNAME=commerce
export SPRING_DATASOURCE_PASSWORD=commerce-local
java -jar bootstrap/bootstrap-api/build/libs/bootstrap-api.jar --server.port=18082
```

서버가 시작되면 상품을 등록할 수 있다. 성공 응답은 `201`과 상품 ID를 반환한다.

```sh
curl -i http://127.0.0.1:18082/api/v1/products \
  -H 'Content-Type: application/json' \
  -d '{"name":"텀블러","price":12500.50,"stockQuantity":20}'
```

Swagger UI는 `http://127.0.0.1:18082/swagger-ui.html`에서 확인한다. 종료할 때는 서버를 중지한 뒤 `docker compose down`을 실행한다.

### 상품 목록 캐시

로컬에서 상품 목록 캐시를 사용하려면 서버를 실행하기 전에 Redis를 띄우고 아래 설정을 추가한다.

```sh
docker compose up --wait redis
export SPRING_DATA_REDIS_PORT="${COMMERCE_REDIS_PORT:-16379}"
export COMMERCE_CACHE_PRODUCTS_ENABLED=true
```

목록은 조회 조건별로 30초 동안 캐시된다. 상품 변경이 커밋되면 기존 목록을 무효화하고, Redis 연결이 끊기면 MySQL에서 읽는다.

### 외부 공유용 API 문서

서비스를 실행한 상태에서 Node.js와 npm이 설치된 터미널에서 `./gradlew generateApiDocs`를 실행한다. 생성 결과는 `build/api-docs/index.html`에 저장된다. 서비스가 다른 주소에서 실행 중이면 `-PapiDocsBaseUrl=http://127.0.0.1:8081`처럼 지정한다.
