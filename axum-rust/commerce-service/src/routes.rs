mod order;
mod product;

use axum::{
    Router,
    extract::{RawPathParams, State, rejection::RawPathParamsRejection},
    response::Response,
    routing::{get, patch, post},
};
use commerce_core::{self as domain, Amount, Commerce};
use common::http::{self, Error};
use serde_json::Number;
use std::{collections::HashMap, sync::Arc};

pub const ROUTES: &[(&str, &str, bool)] = &[
    ("/api/v1/products", "GET", false),
    ("/api/v1/products/{productId}", "GET", false),
    ("/api/v1/orders", "GET", false),
    ("/api/v1/orders", "POST", true),
    ("/api/v1/orders/{orderId}", "GET", false),
    ("/api/v1/orders/{orderId}/cancel", "POST", false),
    ("/api/v1/admin/orders", "GET", false),
    ("/api/v1/admin/orders/{orderId}", "GET", false),
    ("/api/v1/admin/orders/{orderId}/ship", "POST", false),
    ("/api/v1/admin/orders/{orderId}/deliver", "POST", false),
    ("/api/v1/admin/products", "POST", true),
    ("/api/v1/admin/products/{productId}", "PATCH", true),
    ("/api/v1/admin/products/{productId}", "DELETE", false),
    (
        "/api/v1/admin/products/{productId}/stop-sale",
        "POST",
        false,
    ),
    (
        "/api/v1/admin/products/{productId}/resume-sale",
        "POST",
        false,
    ),
];

pub fn router(application: Commerce) -> Router {
    Router::new()
        .route("/api/v1/products", get(product::products))
        .route("/api/v1/products/{productId}", get(product::product))
        .route("/api/v1/orders", get(order::orders).post(order::place))
        .route("/api/v1/orders/{orderId}", get(order::order))
        .route("/api/v1/orders/{orderId}/cancel", post(order::cancel))
        .route("/api/v1/admin/orders", get(order::admin_orders))
        .route("/api/v1/admin/orders/{orderId}", get(order::admin_order))
        .route("/api/v1/admin/orders/{orderId}/ship", post(order::ship))
        .route(
            "/api/v1/admin/orders/{orderId}/deliver",
            post(order::deliver),
        )
        .route("/api/v1/admin/products", post(product::register))
        .route(
            "/api/v1/admin/products/{productId}",
            patch(product::update).delete(product::delete),
        )
        .route(
            "/api/v1/admin/products/{productId}/stop-sale",
            post(product::stop),
        )
        .route(
            "/api/v1/admin/products/{productId}/resume-sale",
            post(product::resume),
        )
        .with_state(Arc::new(application))
}

type App = State<Arc<Commerce>>;
type Params = Result<RawPathParams, RawPathParamsRejection>;
type Reply = Result<Response, Error>;

fn error(error: domain::Error) -> Error {
    match error {
        domain::Error::Invalid => Error::Invalid,
        domain::Error::ProductMissing => Error::ProductMissing,
        domain::Error::ProductStopped => Error::ProductStopped,
        domain::Error::Stock => Error::Stock,
        domain::Error::OrderMissing => Error::OrderMissing,
        domain::Error::OrderStatus => Error::OrderStatus,
        domain::Error::OrderChanged => Error::OrderChanged,
        domain::Error::MemberMissing => Error::OrderMemberMissing,
        domain::Error::MemberUnavailable => Error::OrderMemberUnavailable,
        domain::Error::DuplicateOrder => Error::DuplicateOrder,
        domain::Error::IdempotencyUnavailable => Error::IdempotencyUnavailable,
        domain::Error::Unavailable | domain::Error::CommitUnknown => Error::Unavailable,
        domain::Error::Internal => Error::Internal,
    }
}

fn path_id(params: Params) -> Result<i64, Error> {
    let params = params.map_err(|_| Error::Invalid)?;
    http::id(params.iter().next().ok_or(Error::Invalid)?.1)
}

fn amount(value: Amount) -> Number {
    value.to_string().parse().expect("정확한 금액")
}

struct Query(HashMap<String, String>);

impl Query {
    fn new(raw: Option<String>) -> Self {
        let mut pairs = HashMap::new();
        if let Some(raw) = raw {
            for (key, value) in url::form_urlencoded::parse(raw.as_bytes()) {
                pairs
                    .entry(key.into_owned())
                    .or_insert_with(|| value.into_owned());
            }
        }
        Self(pairs)
    }

    fn get(&self, name: &str) -> Option<&str> {
        self.0
            .get(name)
            .map(String::as_str)
            .filter(|value| !value.is_empty())
    }

    fn size(&self) -> Result<u32, Error> {
        self.integer("size", 20, 1, 100)
    }

    fn integer(&self, name: &str, default: u32, min: u32, max: u32) -> Result<u32, Error> {
        let Some(value) = self.get(name) else {
            return Ok(default);
        };
        if !value.bytes().all(|byte| byte.is_ascii_digit()) {
            return Err(Error::Invalid);
        }
        value
            .parse::<u32>()
            .ok()
            .filter(|size| (min..=max).contains(size))
            .ok_or(Error::Invalid)
    }
}
