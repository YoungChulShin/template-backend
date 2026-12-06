# 상품·주문 서비스

이 디렉터리에서 Java 25를 설정하고 서비스를 빌드한다.

```sh
sdk env install
sdk env
./gradlew clean build
```

내장 HTTP 서버를 실행한다. 아래 명령은 `18082` 포트를 사용한다.

```sh
java -jar bootstrap/bootstrap-api/build/libs/bootstrap-api.jar --server.port=18082
```

로그에 `Started CommerceApplication`이 출력되면 기동이 완료된 것이다.
