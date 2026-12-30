use axum::{
    Json,
    http::StatusCode,
    response::{IntoResponse, Response},
};
use chrono::SecondsFormat;
use serde_json::{Value, json};

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Error {
    Invalid,
    TooLarge,
    NotAcceptable,
    Media,
    Missing,
    Method,
    Internal,
    Unavailable,
    DuplicatePhone,
    MemberMissing,
    ProductMissing,
    ProductStopped,
    Stock,
    OrderMissing,
    OrderStatus,
    OrderChanged,
    OrderMemberMissing,
    OrderMemberUnavailable,
    DuplicateOrder,
    IdempotencyUnavailable,
}

impl IntoResponse for Error {
    fn into_response(self) -> Response {
        let (status, code, message) = match self {
            Self::Invalid => (400, "INVALID_REQUEST", "요청 내용을 확인해 주세요."),
            Self::TooLarge => (413, "INVALID_REQUEST", "요청 내용을 확인해 주세요."),
            Self::NotAcceptable => (406, "INVALID_REQUEST", "요청 내용을 확인해 주세요."),
            Self::Media => (
                415,
                "UNSUPPORTED_MEDIA_TYPE",
                "지원하지 않는 요청 본문 형식입니다.",
            ),
            Self::Missing => (404, "RESOURCE_NOT_FOUND", "요청한 주소를 찾을 수 없습니다."),
            Self::Method => (
                405,
                "METHOD_NOT_ALLOWED",
                "지원하지 않는 HTTP 메서드입니다.",
            ),
            Self::Internal => (
                500,
                "INTERNAL_ERROR",
                "일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.",
            ),
            Self::Unavailable => (
                503,
                "SERVICE_UNAVAILABLE",
                "지금은 요청을 처리할 수 없습니다. 잠시 후 다시 시도해 주세요.",
            ),
            Self::DuplicatePhone => (
                409,
                "DUPLICATE_PHONE_NUMBER",
                "이미 가입된 휴대폰 번호입니다.",
            ),
            Self::MemberMissing => (404, "MEMBER_NOT_FOUND", "회원을 찾을 수 없습니다."),
            Self::ProductMissing => (404, "PRODUCT_NOT_FOUND", "상품을 찾을 수 없습니다."),
            Self::ProductStopped => (
                409,
                "PRODUCT_NOT_ON_SALE",
                "판매 중인 상품만 주문할 수 있습니다.",
            ),
            Self::Stock => (409, "INSUFFICIENT_STOCK", "상품 재고가 부족합니다."),
            Self::OrderMissing => (404, "ORDER_NOT_FOUND", "주문을 찾을 수 없습니다."),
            Self::OrderStatus => (
                409,
                "ORDER_STATUS_NOT_ALLOWED",
                "현재 주문 상태에서는 처리할 수 없습니다.",
            ),
            Self::OrderChanged => (
                409,
                "ORDER_CONCURRENT_MODIFICATION",
                "다른 요청이 주문을 먼저 변경했습니다. 다시 시도해 주세요.",
            ),
            Self::OrderMemberMissing => (
                404,
                "ORDER_MEMBER_NOT_FOUND",
                "주문할 회원을 찾을 수 없습니다.",
            ),
            Self::OrderMemberUnavailable => (
                503,
                "ORDER_MEMBER_LOOKUP_UNAVAILABLE",
                "주문자 정보를 확인할 수 없습니다.",
            ),
            Self::DuplicateOrder => (
                409,
                "ORDER_REQUEST_DUPLICATED",
                "이미 처리했거나 처리 중인 주문 요청입니다.",
            ),
            Self::IdempotencyUnavailable => (
                503,
                "ORDER_IDEMPOTENCY_UNAVAILABLE",
                "일시적으로 주문할 수 없습니다. 잠시 후 다시 시도해 주세요.",
            ),
        };
        (
            StatusCode::from_u16(status).expect("유효한 HTTP 상태"),
            Json(json!({
                "success": false, "data": null, "error": {"code": code, "message": message},
            })),
        )
            .into_response()
    }
}

pub fn success(status: StatusCode, value: Value) -> Response {
    (
        status,
        Json(json!({"success": true, "data": value, "error": null})),
    )
        .into_response()
}

pub fn ok(value: Value) -> Response {
    success(StatusCode::OK, value)
}
pub fn created(value: Value) -> Response {
    success(StatusCode::CREATED, value)
}

pub fn timestamp(time: chrono::NaiveDateTime) -> String {
    time.and_utc().to_rfc3339_opts(SecondsFormat::Micros, true)
}
