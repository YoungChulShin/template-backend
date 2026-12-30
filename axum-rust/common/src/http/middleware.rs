use super::{
    logging::{log, logged_body, valid_field},
    request::{read_body, user_id},
    response::Error,
    trace::Trace,
};
use crate::{limit, setting};
use anyhow::{Result, ensure};
use axum::{
    Router,
    body::{Body, to_bytes},
    extract::{MatchedPath, Request, State},
    http::{HeaderValue, Method, StatusCode, header},
    middleware::{self, Next},
    response::{IntoResponse, Response},
};
use serde_json::{Value, json};
use std::{collections::HashSet, sync::Arc, time::Instant};
use tokio::sync::Semaphore;
use tokio_util::task::TaskTracker;

type Routes = &'static [(&'static str, &'static str, bool)];

#[derive(Clone)]
struct Policy {
    service: &'static str,
    routes: Routes,
    requests: TaskTracker,
    permits: Arc<Semaphore>,
    max_body: usize,
    redact: Arc<HashSet<String>>,
}

pub fn api(
    router: Router,
    service: &'static str,
    routes: Routes,
    requests: TaskTracker,
    private_fields: &str,
) -> Result<Router> {
    let redact = setting("HTTP_REDACT_FIELDS", private_fields)?;
    let fields: HashSet<_> = redact
        .split(',')
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_ascii_lowercase)
        .collect();
    ensure!(
        fields.iter().all(|s| valid_field(s)),
        "개인정보 필드 설정이 잘못되었습니다"
    );
    Ok(router
        .fallback(|| async { Error::Missing })
        .layer(middleware::from_fn_with_state(
            Policy {
                service,
                routes,
                requests,
                permits: Arc::new(Semaphore::new(limit("HTTP_MAX_IN_FLIGHT", 500)? as usize)),
                max_body: limit("HTTP_MAX_BODY_BYTES", 1_048_576)? as usize,
                redact: Arc::new(fields),
            },
            process,
        )))
}

async fn process(State(policy): State<Policy>, mut request: Request, next: Next) -> Response {
    if !request.uri().path().starts_with("/api/") {
        return next.run(request).await;
    }
    let start = Instant::now();
    let trace = Trace::from_headers(request.headers());
    let method = request.method().clone();
    let effective = if method == Method::HEAD {
        "GET"
    } else {
        method.as_str()
    };
    let pattern = request
        .extensions()
        .get::<MatchedPath>()
        .map(|path| path.as_str().to_owned());
    let route = pattern.as_deref().and_then(|path| {
        policy
            .routes
            .iter()
            .find(|(route, verb, _)| *route == path && *verb == effective)
    });
    let mut fields = json!({
        "http_method": method.as_str(),
        "url_path": if policy.service == "member-service" { route.map_or("/api/**", |route| route.0) } else { request.uri().path() },
    });
    if let Some((path, _, _)) = route {
        fields["url_pattern"] = json!(path);
    }
    if let Ok(member) = user_id(request.headers()) {
        fields["user_id"] = json!(member);
    }

    let permit = policy.permits.clone().try_acquire_owned();
    let mut early = None;
    let mut input = None;
    if permit.is_err() {
        early = Some(Error::Unavailable);
    } else if let Some((_, _, expects_json)) = route {
        match read_body(&mut request, *expects_json, policy.max_body).await {
            Ok((value, size)) => {
                if size <= 10_240
                    && let Some(value) = value.as_ref()
                    && (policy.service != "member-service" || value.is_object())
                {
                    fields["request_body"] = logged_body(
                        value.clone(),
                        &policy.redact,
                        policy.service == "member-service",
                    );
                }
                input = value;
            }
            Err(error) => early = Some(error),
        }
    }

    log(
        policy.service,
        Some(&trace),
        "INFO",
        "요청을 받았습니다",
        fields.clone(),
    );
    request.extensions_mut().insert(trace.clone());
    request
        .extensions_mut()
        .insert(input.unwrap_or(Value::Null));

    let tasks = policy.requests.clone();
    let handling = async move {
        let _permit = permit;
        let mut response = match early {
            Some(error) => error.into_response(),
            None => next.run(request).await,
        };
        if response.status() == StatusCode::METHOD_NOT_ALLOWED {
            let allow = response.headers().get(header::ALLOW).cloned();
            response = Error::Method.into_response();
            if let Some(allow) = allow {
                response.headers_mut().insert(header::ALLOW, allow);
            }
        }
        response.headers_mut().insert(
            "trace-id",
            HeaderValue::from_str(&trace.id).expect("16진수 추적 번호"),
        );
        fields
            .as_object_mut()
            .expect("로그 필드")
            .remove("request_body");
        fields["http_status"] = json!(response.status().as_u16());
        fields["elapsed_ms"] = json!(start.elapsed().as_micros() as f64 / 1000.0);

        if response
            .headers()
            .get(header::CONTENT_TYPE)
            .and_then(|value| value.to_str().ok())
            .is_some_and(|value| value.starts_with("application/json"))
        {
            let (parts, body) = response.into_parts();
            response = match to_bytes(body, usize::MAX).await {
                Ok(bytes) => {
                    if let Ok(value) = serde_json::from_slice(&bytes) {
                        fields["response_body"] = logged_body(value, &policy.redact, false);
                    }
                    Response::from_parts(parts, Body::from(bytes))
                }
                Err(_) => Error::Internal.into_response(),
            };
        }
        let level = if response.status().is_server_error() {
            "ERROR"
        } else {
            "INFO"
        };
        log(
            policy.service,
            Some(&trace),
            level,
            "요청에 응답했습니다",
            fields,
        );
        response
    };
    if matches!(method, Method::GET | Method::HEAD) {
        handling.await
    } else {
        tasks
            .spawn(handling)
            .await
            .unwrap_or_else(|_| Error::Internal.into_response())
    }
}

#[cfg(test)]
mod tests {
    use super::super::response::ok;
    use super::*;
    use axum::routing::get;
    use tokio::{
        io::{AsyncReadExt, AsyncWriteExt},
        net::{TcpListener, TcpStream},
        sync::Notify,
        time::{Duration, timeout},
    };

    async fn request(address: std::net::SocketAddr, path: &str) -> String {
        let mut stream = TcpStream::connect(address).await.unwrap();
        let request =
            format!("GET {path} HTTP/1.1\r\nHost: {address}\r\nConnection: close\r\n\r\n");
        stream.write_all(request.as_bytes()).await.unwrap();
        let mut response = String::new();
        stream.read_to_string(&mut response).await.unwrap();
        response
    }

    #[tokio::test]
    async fn concurrency_limit_rejects_immediately_and_exempts_health() {
        let entered = Arc::new(Notify::new());
        let released = Arc::new(Notify::new());
        let wait = {
            let entered = entered.clone();
            let released = released.clone();
            move || {
                let entered = entered.clone();
                let released = released.clone();
                async move {
                    entered.notify_one();
                    released.notified().await;
                    ok(Value::Null)
                }
            }
        };
        let policy = Policy {
            service: "member-service",
            routes: &[("/api/v1/members", "GET", false)],
            requests: TaskTracker::new(),
            permits: Arc::new(Semaphore::new(1)),
            max_body: 1024,
            redact: Arc::new(HashSet::new()),
        };
        let router = Router::new()
            .route("/api/v1/members", get(wait))
            .layer(middleware::from_fn_with_state(policy, process))
            .route("/actuator/health/readiness", get(|| async { "UP" }));
        let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
        let addr = listener.local_addr().unwrap();
        let server = tokio::spawn(async {
            axum::serve(listener, router).await.unwrap();
        });
        let accepted = tokio::spawn(request(addr, "/api/v1/members"));
        timeout(Duration::from_secs(1), entered.notified())
            .await
            .unwrap();
        let rejected = timeout(Duration::from_secs(1), request(addr, "/api/v1/members"))
            .await
            .unwrap();
        assert!(rejected.starts_with("HTTP/1.1 503"));
        assert!(rejected.contains("trace-id: ") && rejected.contains("SERVICE_UNAVAILABLE"));
        let health = timeout(
            Duration::from_secs(1),
            request(addr, "/actuator/health/readiness"),
        )
        .await
        .unwrap();
        assert!(health.starts_with("HTTP/1.1 200"));
        released.notify_one();
        assert!(accepted.await.unwrap().starts_with("HTTP/1.1 200"));
        released.notify_one();
        assert!(
            request(addr, "/api/v1/members")
                .await
                .starts_with("HTTP/1.1 200")
        );
        server.abort();
    }
}
