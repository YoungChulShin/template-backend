## 변경 이력

### v0.9.0 (2026-12-29)

- 본문의 한 객체에 같은 이름이 두 번 나오면 `400 INVALID_REQUEST`를 반환한다. 전에는 마지막 값을 받았다.

### v0.8.0 (2026-12-28)

- 가입한 휴대폰 번호로 회원을 찾는 로그인 `POST /api/v1/members/login`을 추가했다. 가입하지 않은 번호면 `404 MEMBER_NOT_FOUND`를 반환한다. 본인인지는 확인하지 않는다.
- 본문의 값이 명세와 타입이 다르면 `400 INVALID_REQUEST`를 반환한다. 전에는 문자열 자리의 숫자나 숫자 자리의 문자열을 바꿔서 받았다.

### v0.7.0 (2026-12-27)

- 요청 본문을 1MB로 제한했다. 넘으면 `413 INVALID_REQUEST`를 반환한다.
- `Accept`가 JSON을 허용하지 않으면 요청을 처리하기 전에 `406 INVALID_REQUEST`를 반환한다. 전에는 등록이나 주문을 처리한 뒤 `406`을 반환했다.

### v0.6.0 (2026-12-25)

- 요청이 몰리거나 DB가 제때 응답하지 않아 처리하지 못하면 `500 INTERNAL_ERROR` 대신 `503 SERVICE_UNAVAILABLE`을 반환한다. 잠시 후 다시 요청할 수 있다.

### v0.5.0 (2026-12-24)

- 성공과 실패의 응답 본문을 `success`, `data`, `error`로 통일했다. 기존 클라이언트는 응답을 읽는 코드를 바꿔야 한다.
  - 성공하면 `success`는 `true`이고, 지금까지 본문에 바로 담던 결과를 `data`에 담는다. `error`는 `null`이다.
  - 실패하면 `success`는 `false`이고 `error.code`와 `error.message`에 이유를 담는다. `data`는 `null`이다. 형식은 `application/problem+json`에서 `application/json`으로 바뀌었고, `detail`은 `error.message`로 바뀌었다.
- 오류의 HTTP 상태와 오류 코드는 바뀌지 않았다.
- 응답의 추적 번호 헤더 이름을 `X-Trace-Id`에서 `Trace-Id`로 바꿨다.

### v0.4.0 (2026-12-24)

- 상태 확인 주소 `/actuator/health/liveness`(생존), `/actuator/health/readiness`(요청 수신 준비), `/actuator/health`(DB를 포함한 전체 상태)를 추가했다. 정상이면 `200`, 아니면 `503`을 반환한다.

### v0.3.0 (2026-12-23)

- 모든 오류를 `code`와 `detail`이 있는 `application/problem+json` 형식으로 응답한다. 지금까지 형식이 달랐던 오류에 다음 코드를 추가했다. HTTP 상태는 바뀌지 않았다.
  - 없는 주소: `404 RESOURCE_NOT_FOUND`
  - 지원하지 않는 HTTP 메서드: `405 METHOD_NOT_ALLOWED`
  - 지원하지 않는 요청 본문 형식: `415 UNSUPPORTED_MEDIA_TYPE`
  - 예상하지 못한 서버 오류: `500 INTERNAL_ERROR`

### v0.2.0 (2026-12-23)

- 모든 API 응답의 `X-Trace-Id` 헤더에 요청의 trace ID를 담는다. 요청에 W3C `traceparent` 헤더가 있으면 그 trace ID를 이어받는다. 문의할 때 이 값을 알려 주면 해당 요청의 로그를 찾을 수 있다.

### v0.1.2 (2026-12-21)

- `Clock` 빈을 제거하고 가입 시각을 `Instant.now()`로 구한다. API와 DB 스키마는 바뀌지 않았다.

### v0.1.1 (2026-12-20)

- 회원 조회 응답의 OpenAPI 스키마 이름을 `GetMemberResponse`에서 `FindMemberResponse`로 바꿨다. 응답 JSON 본문은 바뀌지 않았다.

### v0.1.0 (2026-12-06)

- 회원 조회 API `GET /api/v1/members/{memberId}`를 추가했다.
- 조회에 성공하면 회원 ID, 이름, 정규화된 휴대폰 번호, 성별, 가입일시를 반환한다. ID가 유효하지 않으면 `400`, 회원이 없으면 `404`를 반환한다.

### v0.0.0 (2026-12-06)

- 회원 가입 API `POST /api/v1/members`를 추가했다.
- 가입 성공 시 `201`과 회원 ID를 반환한다. 잘못된 요청은 `400`, 이미 가입된 휴대폰 번호는 `409`를 반환한다.
- 회원 이름은 최대 255자, 휴대폰 번호는 하이픈을 제외한 숫자 1~255자리까지 허용한다.
