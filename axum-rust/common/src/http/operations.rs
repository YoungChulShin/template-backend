use crate::db::Database;
use axum::{
    Json, Router,
    http::{StatusCode, header},
    routing::get,
};
use serde_json::json;

pub fn operations(database: Database, openapi: &'static str) -> Router {
    Router::new()
        .route(
            "/actuator/health/liveness",
            get(|| async { Json(json!({"status": "UP"})) }),
        )
        .route(
            "/actuator/health/readiness",
            get(|| async { Json(json!({"status": "UP"})) }),
        )
        .route(
            "/actuator/health",
            get(move || async move {
                if database.healthy().await {
                    (StatusCode::OK, Json(json!({"status": "UP"})))
                } else {
                    (
                        StatusCode::SERVICE_UNAVAILABLE,
                        Json(json!({"status": "DOWN"})),
                    )
                }
            }),
        )
        .route(
            "/openapi.yaml",
            get(move || async move { ([(header::CONTENT_TYPE, "application/yaml")], openapi) }),
        )
}
