# API 공통 규칙

모든 API가 따르는 규칙이다. API별 경로, 요청, 응답은 [회원 서비스](member.yaml)와 [상품·주문 서비스](commerce.yaml)의 OpenAPI 명세에 있다. 업무 규칙은 [도메인 정의](../domain.md)를 따른다.

구현이 만드는 API 문서와 이 명세가 다르면 명세가 기준이다. 명세의 `info.version`이 API 버전이며, 구현도 같은 버전을 쓴다.

## 주소와 메서드

- 업무 API의 주소는 `/api/v1/{리소스}`로 시작한다. 리소스는 복수형 소문자로 쓴다.
- 조회는 `GET`, 생성은 `POST`, 일부 정보 수정은 `PATCH`, 삭제는 `DELETE`를 쓴다. 삭제한 것은 없는 것으로 다루므로 다시 삭제하면 404로 응답한다. 상태를 바꾸는 동작은 `POST /api/v1/orders/{orderId}/cancel`처럼 동작 이름을 주소 끝에 붙인다.
- 운영자가 주문을 조회하고 처리하는 주소는 `/api/v1/admin/orders`로 나눈다. 고객용 주소는 본인의 주문만 다룬다.
- `GET /api/v1/members/login`처럼 식별자 자리에 다른 동작의 이름을 넣어 조회하면, 식별자 형식이 잘못된 조회로 보고 `INVALID_REQUEST`로 거부한다.
- 끝에 `/`가 붙은 주소는 없는 주소로 처리한다.

## 헤더

직접 정의하는 헤더 이름에는 `X-`를 붙이지 않는다([RFC 6648](https://www.rfc-editor.org/rfc/rfc6648)).

| 헤더 | 방향 | 규칙 |
|---|---|---|
| `User-Id` | 요청 | 요청한 회원의 식별자. 1 이상의 정수다. 명세에 필수로 적힌 API에서 없거나 형식이 다르면 `INVALID_REQUEST`로 거부한다. 앞단의 게이트웨이가 인증을 마치고 채운다고 가정하므로, 서비스는 인증하지 않고 이 회원이 있는지도 따로 확인하지 않는다 |
| `Idempotency-Key` | 요청 | 주문하기의 [요청 키](../domain.md#주문-order). 1~64자의 영문, 숫자, `-`, `_`. 없거나 형식이 다르면 `INVALID_REQUEST`로 거부한다 |
| `traceparent` | 요청 | [W3C Trace Context](https://www.w3.org/TR/trace-context/). 있으면 추적 번호를 이어받고, 없으면 새로 만든다 |
| `Trace-Id` | 응답 | 요청의 추적 번호. 성공과 실패 모두에 담는다 |

## 요청

- 본문은 UTF-8 JSON이다. `Content-Type`이 없거나 JSON이 아니면 `UNSUPPORTED_MEDIA_TYPE`, UTF-8로 읽을 수 없으면 `INVALID_REQUEST`로 거부한다. `charset`에 다른 값이 와도 UTF-8로 읽는다.
- 본문을 받지 않는 API에 온 본문은 무시한다.
- 본문은 1MB까지 받는다. 넘으면 413과 `INVALID_REQUEST`로 거부한다.
- 필드 이름은 `stockQuantity`처럼 소문자로 시작하는 카멜 표기를 쓴다.
- 명세에 없는 필드와 조회 조건은 무시한다.
- 해석할 수 없는 JSON, 빠진 필수 값, 타입이나 범위가 다른 값은 `INVALID_REQUEST`로 거부한다. 정수 자리에 `1.5`가 오면 소수를 버리지 않고 거부하고, 문자열 자리의 `123`이나 숫자 자리의 `"123"`도 바꿔서 받지 않고 거부하며, `1.0`이나 `1e0`처럼 쓴 정수도 거부한다.
- 상태 같은 정해진 값은 대문자로 쓰며 대소문자를 구분한다.
- 조회 조건을 `size=`처럼 비워 보내면 보내지 않은 것과 같게 처리한다.

## 응답

성공과 실패 모두 같은 모양의 JSON으로 응답한다. 본문이 없는 응답은 쓰지 않는다. 상태 확인 주소는 예외다.

```json
{ "success": true, "data": { "orderId": 86 }, "error": null }
```

```json
{ "success": false, "data": null, "error": { "code": "INSUFFICIENT_STOCK", "message": "상품 재고가 부족합니다." } }
```

- `success`, `data`, `error`는 값이 없어도 빼지 않고 `null`로 보낸다. 돌려줄 결과가 없는 성공도 `data`가 `null`이다.
- 생성은 `201`, 그 밖의 성공은 `200`이다.
- 클라이언트가 `Accept`로 JSON을 받지 않겠다고 하면 업무를 처리하기 전에 406과 `INVALID_REQUEST`로 거부한다. `Accept`가 없으면 JSON을 받는 것으로 본다. 이때를 포함해 오류 본문은 항상 JSON이다.

| 값 | JSON 표현 |
|---|---|
| 식별자, 수량 | 숫자 |
| 금액 | 숫자. 지수로 쓰지 않는다. `12500.5`와 `12500.50`은 같은 값이다 |
| 시각 | UTC ISO 8601 문자열. 예: `2026-12-20T01:23:45.123456Z`. 소수 초는 0~6자리이며, 끝의 0은 생략할 수 있다 |

## 목록

한 번에 가져올 개수는 `size`로 받는다. 기본값은 20, 범위는 1~100이다. 결과가 없으면 `404`가 아니라 빈 `content`로 응답한다.

| 방식 | 쓰는 곳 | 요청 | 응답 |
|---|---|---|---|
| 이어서 조회 | 무한 스크롤. 상품 목록, 운영자 주문 목록 | 마지막으로 받은 항목의 식별자. 처음에는 보내지 않는다 | `content`, `hasNext` |
| 페이지 번호 | 페이지를 골라 이동하는 화면. 내 주문 목록 | 0부터 시작하는 `page`. 기본값은 0 | `content`, `currentPage`, `totalPages`, `totalElements`, `size`, `hasNext`, `hasPrevious` |

이어서 조회하는 방식은 전체 개수를 세지 않는다. 마지막 페이지를 넘은 `page`는 오류가 아니라 빈 `content`로 응답한다. `hasPrevious`는 항목이 있는지와 관계없이 `page`가 0보다 크면 `true`다. 결과가 없으면 `totalPages`는 0이다.

## 오류

실패도 HTTP 상태로 구분하며 `200`으로 응답하지 않는다. 예상한 실패는 4xx, 버그나 장애는 5xx다. 다른 서비스의 장애로 처리하지 못해도 5xx다.

클라이언트는 `code`로 오류를 구분한다. `message`는 사용자에게 보여 줄 수 있는 한글 문장이며, 잘못된 필드 이름이나 내부 오류 내용을 담지 않는다. 문구도 모든 구현이 같게 쓴다.

### 모든 API에서 나올 수 있는 오류

OpenAPI 명세에는 `INVALID_REQUEST`만 API별로 적고, 나머지는 적지 않는다.

| 코드 | 상태 | 메시지 | 경우 |
|---|---|---|---|
| `INVALID_REQUEST` | 400 | 요청 내용을 확인해 주세요. | 요청의 형식이나 값이 잘못됐다 |
| `RESOURCE_NOT_FOUND` | 404 | 요청한 주소를 찾을 수 없습니다. | 없는 주소다 |
| `METHOD_NOT_ALLOWED` | 405 | 지원하지 않는 HTTP 메서드입니다. | 주소는 있지만 메서드가 다르다. `Allow` 헤더에 명세에 있는 메서드를 담는다. 프레임워크가 더하는 `HEAD`, `OPTIONS`는 있어도 된다 |
| `UNSUPPORTED_MEDIA_TYPE` | 415 | 지원하지 않는 요청 본문 형식입니다. | 본문이 JSON이 아니다 |
| `INTERNAL_ERROR` | 500 | 일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요. | 예상하지 못한 오류다 |
| `SERVICE_UNAVAILABLE` | 503 | 지금은 요청을 처리할 수 없습니다. 잠시 후 다시 시도해 주세요. | 요청이 몰리거나, DB에 연결할 수 없거나 제때 응답하지 않는다. 다른 트랜잭션과 서로 잠가(교착) 되돌린 경우도 포함한다 |

그 밖의 4xx는 해당 상태에 `INVALID_REQUEST`를 담는다. 헤더가 너무 크거나 HTTP 형식이 잘못돼 웹 서버가 먼저 거절한 요청은 공통 형식으로 응답하지 않아도 된다.

### 업무 오류

| 코드 | 상태 | 메시지 |
|---|---|---|
| `DUPLICATE_PHONE_NUMBER` | 409 | 이미 가입된 휴대폰 번호입니다. |
| `MEMBER_NOT_FOUND` | 404 | 회원을 찾을 수 없습니다. |
| `PRODUCT_NOT_FOUND` | 404 | 상품을 찾을 수 없습니다. |
| `PRODUCT_NOT_ON_SALE` | 409 | 판매 중인 상품만 주문할 수 있습니다. |
| `INSUFFICIENT_STOCK` | 409 | 상품 재고가 부족합니다. |
| `ORDER_NOT_FOUND` | 404 | 주문을 찾을 수 없습니다. |
| `ORDER_STATUS_NOT_ALLOWED` | 409 | 현재 주문 상태에서는 처리할 수 없습니다. |
| `ORDER_CONCURRENT_MODIFICATION` | 409 | 다른 요청이 주문을 먼저 변경했습니다. 다시 시도해 주세요. |
| `ORDER_MEMBER_NOT_FOUND` | 404 | 주문할 회원을 찾을 수 없습니다. |
| `ORDER_MEMBER_LOOKUP_UNAVAILABLE` | 503 | 주문자 정보를 확인할 수 없습니다. |
| `ORDER_REQUEST_DUPLICATED` | 409 | 이미 처리했거나 처리 중인 주문 요청입니다. |
| `ORDER_IDEMPOTENCY_UNAVAILABLE` | 503 | 일시적으로 주문할 수 없습니다. 잠시 후 다시 시도해 주세요. |

## 검사 순서

1. 주소, 메서드, `Accept`, `Content-Type`, 본문 크기
2. 헤더, 조회 조건, 본문의 형식과 범위
3. 업무 규칙

앞 단계에서 거부한 요청은 아무것도 바꾸지 않는다. 형식이 잘못된 주문하기 요청은 요청 키도 저장하지 않는다.
