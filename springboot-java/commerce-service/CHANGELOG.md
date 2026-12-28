## 변경 이력

### v0.24.0 (2026-12-29)

- 본문의 한 객체에 같은 이름이 두 번 나오면 `400 INVALID_REQUEST`를 반환한다. 전에는 마지막 값을 받았다.

### v0.23.0 (2026-12-28)

- 운영자가 쓰는 상품 등록, 정보 수정, 판매 중지, 판매 재개, 삭제의 주소를 `/api/v1/products`에서 `/api/v1/admin/products`로 옮겼다. 이전 주소로 보내면 `404`나 `405`를 반환한다. 상품 목록과 상세 조회 주소는 그대로다.

### v0.22.0 (2026-12-28)

- 주문 상세의 주문항목에 주문할 때의 상품 이름 `productName`을 추가했다. 이후 상품 이름을 바꾸거나 상품을 삭제해도 바뀌지 않는다.
- 운영자가 모든 회원의 주문을 조회하는 `GET /api/v1/admin/orders`와 `GET /api/v1/admin/orders/{orderId}`를 추가했다. 목록은 상태로 거를 수 있고, 마지막으로 받은 주문의 ID를 `lastOrderId`로 보내 이어서 조회한다.
- 운영자가 쓰는 주문 발송과 배송 완료의 주소를 `POST /api/v1/admin/orders/{orderId}/ship`, `POST /api/v1/admin/orders/{orderId}/deliver`로 옮겼다. 이전 주소는 `404`를 반환한다.
- 본문의 값이 명세와 타입이 다르면 `400 INVALID_REQUEST`를 반환한다. 전에는 문자열 자리의 숫자나 숫자 자리의 문자열을 바꿔서 받았다.

### v0.21.0 (2026-12-28)

- 상품 삭제 `DELETE /api/v1/products/{productId}`를 추가했다. 삭제한 상품은 목록에서 빠지고, 조회·수정·판매 중지와 재개·주문·삭제하면 `404 PRODUCT_NOT_FOUND`를 반환한다. 이미 받은 주문은 그대로 조회하고 취소할 수 있다.

### v0.20.0 (2026-12-27)

- 요청 본문을 1MB로 제한했다. 넘으면 `413 INVALID_REQUEST`를 반환한다.
- `Accept`가 JSON을 허용하지 않으면 요청을 처리하기 전에 `406 INVALID_REQUEST`를 반환한다. 전에는 등록이나 주문을 처리한 뒤 `406`을 반환했다.
- 한 번에 주문할 수 있는 항목을 100개로 제한했다. 넘으면 `400`을 반환한다.
- 주문을 저장했는지 알 수 없는 오류가 나면 같은 `Idempotency-Key`로 다시 보내도 1분 동안 주문하지 않고 `409 ORDER_REQUEST_DUPLICATED`를 반환한다. 두 번 주문되는 것을 막는다.

### v0.19.0 (2026-12-25)

- 요청이 몰리거나 DB가 제때 응답하지 않아 처리하지 못하면 `500 INTERNAL_ERROR` 대신 `503 SERVICE_UNAVAILABLE`을 반환한다. 잠시 후 다시 요청할 수 있다.

### v0.18.0 (2026-12-24)

- 주문하기 `POST /api/v1/orders`에 필수 헤더 `Idempotency-Key`를 추가했다. 주문 요청마다 새로 만든 고유한 값(64자 이하의 영문, 숫자, `-`, `_`. UUID 권장)을 보낸다. 없거나 형식이 다르면 `400`을 반환한다.
  - 1분 안에 같은 값으로 다시 요청하면 주문하지 않고 `409 ORDER_REQUEST_DUPLICATED`를 반환한다. 주문에 실패한 요청은 같은 값으로 바로 다시 보낼 수 있다.
  - 중복 요청인지 확인할 수 없으면 주문하지 않고 `503 ORDER_IDEMPOTENCY_UNAVAILABLE`을 반환한다.

### v0.17.0 (2026-12-24)

- 성공과 실패의 응답 본문을 `success`, `data`, `error`로 통일했다. 기존 클라이언트는 응답을 읽는 코드를 바꿔야 한다.
  - 성공하면 `success`는 `true`이고, 지금까지 본문에 바로 담던 결과를 `data`에 담는다. `error`는 `null`이다.
  - 실패하면 `success`는 `false`이고 `error.code`와 `error.message`에 이유를 담는다. `data`는 `null`이다. 형식은 `application/problem+json`에서 `application/json`으로 바뀌었고, `detail`은 `error.message`로 바뀌었다.
- 오류의 HTTP 상태와 오류 코드는 바뀌지 않았다.
- 내 주문 목록 조회의 `data`는 `content`, `currentPage`, `totalPages`, `totalElements`, `size`, `hasNext`, `hasPrevious`를 담는다. `items`는 `content`로, `page`는 `currentPage`로 이름이 바뀌었다.
- 상품 목록 조회를 마지막으로 받은 상품 다음부터 이어서 조회하는 방식으로 바꿨다.
  - 요청에서 `page`를 없애고 `lastProductId`를 추가했다. 처음에는 보내지 않고, 이어서 조회할 때 마지막으로 받은 상품의 ID를 보낸다. `page`를 보내면 무시하고 처음부터 조회한다.
  - `data`는 `content`와 `hasNext`만 담는다. 전체 상품 수(`totalElements`)는 더 이상 제공하지 않는다.
- 본문이 없는 `204`를 반환하던 판매 중지·재개, 주문 발송·배송 완료·취소는 `200`과 공통 응답을 반환한다. `data`는 `null`이다.
- 요청 사용자 헤더 이름을 `X-User-Id`에서 `User-Id`로 바꿨다. 이전 이름으로 보내면 `400`을 반환한다.
- 응답의 추적 번호 헤더 이름을 `X-Trace-Id`에서 `Trace-Id`로 바꿨다.

### v0.16.0 (2026-12-24)

- 상태 확인 주소 `/actuator/health/liveness`(생존), `/actuator/health/readiness`(요청 수신 준비), `/actuator/health`(DB를 포함한 전체 상태)를 추가했다. 정상이면 `200`, 아니면 `503`을 반환한다.

### v0.15.0 (2026-12-23)

- 모든 오류를 `code`와 `detail`이 있는 `application/problem+json` 형식으로 응답한다. 지금까지 형식이 달랐던 오류에 다음 코드를 추가했다. HTTP 상태는 바뀌지 않았다.
  - 없는 주소: `404 RESOURCE_NOT_FOUND`
  - 지원하지 않는 HTTP 메서드: `405 METHOD_NOT_ALLOWED`
  - 지원하지 않는 요청 본문 형식: `415 UNSUPPORTED_MEDIA_TYPE`
  - 예상하지 못한 서버 오류: `500 INTERNAL_ERROR`

### v0.14.0 (2026-12-23)

- 모든 API 응답의 `X-Trace-Id` 헤더에 요청의 trace ID를 담는다. 요청에 W3C `traceparent` 헤더가 있으면 그 trace ID를 이어받는다. 문의할 때 이 값을 알려 주면 해당 요청의 로그를 찾을 수 있다.

### v0.13.1 (2026-12-22)

- 주문 완료·발송·취소 알림을 비동기로 보낸다. 주문하기, 발송 처리, 주문 취소는 알림 발송을 기다리지 않고 응답한다. 요청과 응답 형식은 바뀌지 않았다.

### v0.13.0 (2026-12-22)

- 요청 사용자를 `X-User-Id` 헤더로 받는다. 주문 상세 조회, 내 주문 목록 조회, 주문 취소가 받던 `X-Member-Id` 헤더는 더 이상 쓰지 않는다.
- 주문하기 `POST /api/v1/orders`의 요청 본문에서 `memberId`를 제거했다. 주문자는 사용자 헤더로 정한다.
- 위 네 API는 사용자 헤더가 없거나 유효하지 않으면 `400`을 반환한다.

### v0.12.2 (2026-12-21)

- `Clock` 빈을 제거하고 현재 시각을 `Instant.now()`로 구한다. 도메인 이벤트는 발생 시각을 받지 않으면 생성 시점을 발생 시각으로 쓴다. API와 DB 스키마는 바뀌지 않았다.

### v0.12.1 (2026-12-21)

- 주문항목의 상품 참조를 Spring Data JDBC `AggregateReference<Product, Long>`으로 바꿨다. 애그리거트 밖에는 지금처럼 상품 ID 값을 내보내며, API와 DB 스키마는 바뀌지 않았다.

### v0.12.0 (2026-12-21)

- 주문 취소 API `POST /api/v1/orders/{orderId}/cancel`을 추가했다. 요청 회원 ID를 `X-Member-Id` 헤더로 받아, 그 회원의 주문 완료 상태 주문을 취소하고 재고를 복원한 뒤 `204`를 반환한다. 처리가 커밋되면 주문자에게 취소 문자를 보내며, 알림 실패는 응답에 영향을 주지 않는다.
- 주문 ID나 요청 회원 ID가 없거나 유효하지 않으면 `400`, 주문이 없거나 다른 회원의 주문이면 `404 ORDER_NOT_FOUND`, 주문 완료 상태가 아니면 `409 ORDER_STATUS_NOT_ALLOWED`, 동시에 들어온 다른 요청이 주문을 먼저 변경했으면 `409 ORDER_CONCURRENT_MODIFICATION`을 반환한다.

### v0.11.0 (2026-12-21)

- 주문 배송 완료 처리 API `POST /api/v1/orders/{orderId}/deliver`를 추가했다. 배송 중 상태의 주문을 배송 완료로 바꾸고 `204`를 반환한다.
- 주문 ID가 유효하지 않으면 `400`, 주문이 없으면 `404 ORDER_NOT_FOUND`, 배송 중 상태가 아니면 `409 ORDER_STATUS_NOT_ALLOWED`, 동시에 들어온 다른 요청이 주문을 먼저 변경했으면 `409 ORDER_CONCURRENT_MODIFICATION`을 반환한다.

### v0.10.0 (2026-12-20)

- 주문 발송 처리 API `POST /api/v1/orders/{orderId}/ship`를 추가했다. 주문 완료 상태의 주문을 배송 중으로 바꾸고 `204`를 반환한다. 처리가 커밋되면 주문자에게 발송 알림톡을 보내며, 알림 실패는 응답에 영향을 주지 않는다.
- 주문 ID가 유효하지 않으면 `400`, 주문이 없으면 `404 ORDER_NOT_FOUND`, 주문 완료 상태가 아니면 `409 ORDER_STATUS_NOT_ALLOWED`, 동시에 들어온 다른 요청이 주문을 먼저 변경했으면 `409 ORDER_CONCURRENT_MODIFICATION`을 반환한다.

### v0.9.0 (2026-12-20)

- 내 주문 목록 조회 API `GET /api/v1/orders`를 추가했다. 요청 회원 ID를 `X-Member-Id` 헤더로 받아 그 회원의 주문을 최신순으로 반환한다. 항목마다 주문 ID, 상태, 총액, 주문일시를 담는다.
- `status`로 필터링할 수 있고, `page`와 `size`의 기본값은 각각 0과 20이다. 요청 회원 ID, 주문 상태, 페이지 값이 없거나 유효하지 않으면 `400`을 반환한다.

### v0.8.0 (2026-12-20)

- 주문 상세 조회 API `GET /api/v1/orders/{orderId}`를 추가했다. 요청 회원 ID를 `X-Member-Id` 헤더로 받고, 주문 상태·총액·주문일시와 주문항목(상품 ID, 주문 가격, 수량, 항목 금액)을 반환한다.
- 주문 ID나 요청 회원 ID가 없거나 유효하지 않으면 `400`, 주문이 없거나 다른 회원의 주문이면 `404 ORDER_NOT_FOUND`를 반환한다.
- OpenAPI 스키마 이름을 `operationId` 기준으로 바꿨다. `ProductResponse` → `FindProductResponse`, `ProductPageResponse` → `ListProductsResponse`(목록 항목은 `ListProductsResponse.Item`), `UpdateProductRequest`·`UpdateProductResponse` → `UpdateProductInfoRequest`·`UpdateProductInfoResponse`. 요청·응답 JSON 본문은 바뀌지 않았다.
- 중첩 항목 스키마 이름이 모두 `Item`이라 하나로 덮어써지던 문제를 고쳤다. 주문하기 요청 항목은 `PlaceOrderRequestItem`, 주문 상세 항목은 `FindOrderResponseItem`, 상품 목록 항목은 `ListProductsResponseItem`이다.

### v0.7.0 (2026-12-18)

- 상품 수정·판매 상태 변경과 주문하기 API에서 상품 동시 변경 오류 `PRODUCT_CONCURRENT_MODIFICATION`을 제거했다. 주문하기 API는 판매 중지와 재고 부족에 대해 `409`를 반환한다.

### v0.6.0 (2026-12-17)

- 주문하기 API `POST /api/v1/orders`를 추가했다. 회원 ID와 항목별 상품 ID·수량을 받아 주문을 만들고, 성공하면 `201`과 `orderId`를 반환한다.
- 잘못된 입력은 `400`, 회원이나 상품이 없으면 `404`, 판매 상태·재고·동시 변경 충돌은 `409`, 회원 서비스를 조회할 수 없으면 `503`으로 응답한다.

### v0.5.0 (2026-12-16)

- 상품 정보 수정과 판매 중지·재개 요청이 같은 상품의 변경과 충돌하면 `409 PRODUCT_CONCURRENT_MODIFICATION`을 반환한다.

### v0.4.0 (2026-12-07)

- 상품 목록 조회 API `GET /api/v1/products`를 추가했다. `saleStatus`로 필터링할 수 있고, `page`와 `size`의 기본값은 각각 0과 20이다.

### v0.3.0 (2026-12-07)

- 상품 상세 조회 API `GET /api/v1/products/{productId}`를 추가했다. 상품 ID, 이름, 가격, 재고, 판매 상태를 반환한다.

### v0.2.0 (2026-12-07)

- 상품 판매 중지 API `POST /api/v1/products/{productId}/stop-sale`와 재개 API `POST /api/v1/products/{productId}/resume-sale`를 추가했다.
- 성공하면 `204`를 반환한다. 같은 동작을 반복해도 판매 상태는 유지된다.

### v0.1.0 (2026-12-06)

- 상품 정보 수정 API `PATCH /api/v1/products/{productId}`를 추가했다. 이름과 가격을 함께 입력하며, 성공하면 `200`과 수정된 정보를 반환한다.
- 잘못된 요청은 `400 INVALID_REQUEST`, 존재하지 않는 상품은 `404 PRODUCT_NOT_FOUND`로 응답한다.

### v0.0.0 (2026-12-06)

- 상품 등록 API `POST /api/v1/products`를 추가했다.
- 등록에 성공하면 `201`과 상품 ID를 반환한다. 잘못된 요청은 `400 INVALID_REQUEST`를 반환한다.
