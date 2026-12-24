## 변경 이력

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
