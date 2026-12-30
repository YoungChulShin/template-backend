use axum::{
    Extension, Router,
    extract::{RawPathParams, State},
    response::Response,
    routing::{get, post},
};
use common::http::{self, Error};
use member_core::{Member, MemberStore, Members};
use serde::Deserialize;
use serde_json::{Value, json};
use std::sync::Arc;

pub const ROUTES: &[(&str, &str, bool)] = &[
    ("/api/v1/members", "POST", true),
    ("/api/v1/members/login", "POST", true),
    ("/api/v1/members/login", "GET", false),
    ("/api/v1/members/{memberId}", "GET", false),
];

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Registration {
    name: String,
    phone_number: String,
    gender: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Login {
    phone_number: String,
}

pub fn router<T: MemberStore + 'static>(store: T) -> Router {
    Router::new()
        .route("/api/v1/members", post(register::<T>))
        .route(
            "/api/v1/members/login",
            post(login::<T>).get(|| async { Error::Invalid }),
        )
        .route("/api/v1/members/{memberId}", get(find::<T>))
        .with_state(Arc::new(Members(store)))
}

fn error(error: member_core::Error) -> Error {
    match error {
        member_core::Error::Invalid => Error::Invalid,
        member_core::Error::DuplicatePhone => Error::DuplicatePhone,
        member_core::Error::Missing => Error::MemberMissing,
        member_core::Error::Unavailable => Error::Unavailable,
        member_core::Error::Internal => Error::Internal,
    }
}

async fn register<T: MemberStore>(
    State(members): State<Arc<Members<T>>>,
    Extension(body): Extension<Value>,
) -> Result<Response, Error> {
    let input: Registration = http::parse(body)?;
    let id = members
        .register(input.name, &input.phone_number, &input.gender)
        .await
        .map_err(error)?;
    Ok(http::created(json!({"id": id})))
}

async fn login<T: MemberStore>(
    State(members): State<Arc<Members<T>>>,
    Extension(body): Extension<Value>,
) -> Result<Response, Error> {
    let input: Login = http::parse(body)?;
    let member = members.login(&input.phone_number).await.map_err(error)?;
    Ok(member_response(member))
}

async fn find<T: MemberStore>(
    State(members): State<Arc<Members<T>>>,
    params: Result<RawPathParams, axum::extract::rejection::RawPathParamsRejection>,
) -> Result<Response, Error> {
    let params = params.map_err(|_| Error::Invalid)?;
    let id = params.iter().next().ok_or(Error::Invalid)?.1;
    let member = members.get(http::id(id)?).await.map_err(error)?;
    Ok(member_response(member))
}

fn member_response(member: Member) -> Response {
    http::ok(json!({
        "id": member.id,
        "name": member.name,
        "phoneNumber": member.phone_number,
        "gender": member.gender.as_str(),
        "registeredAt": http::timestamp(member.registered_at),
    }))
}
