mod breaker;

use anyhow::{Result, ensure};
use async_trait::async_trait;
use axum::{
    body::{Body, Bytes, to_bytes},
    http::{Request, StatusCode, header},
};
use breaker::Breaker;
use commerce_core::{Error, MemberContact, MemberLookup};
use common::{limit, milliseconds, setting};
use http_body_util::Empty;
use hyper::client::conn::http1::{self, SendRequest};
use hyper_util::rt::TokioIo;
use moka::future::Cache;
use serde::Deserialize;
use std::{
    sync::Mutex,
    time::{Duration, Instant},
};
use tokio::net::TcpStream;
use tokio::{
    sync::Semaphore,
    time::{sleep, timeout},
};
use url::Url;

pub struct MemberClient {
    base: Url,
    sockets: Mutex<Vec<SendRequest<Empty<Bytes>>>>,
    connect_time: Duration,
    cache: Cache<i64, MemberContact>,
    permits: Semaphore,
    response_time: Duration,
    retry_pause: Duration,
    retries: u64,
    breaker: Mutex<Breaker>,
}

#[derive(Deserialize)]
struct MemberBody {
    id: i64,
    #[serde(rename = "phoneNumber")]
    phone_number: String,
}
#[derive(Deserialize)]
struct ServiceError {
    code: String,
}
#[derive(Deserialize)]
struct Reply {
    success: bool,
    data: Option<MemberBody>,
    error: Option<ServiceError>,
}

enum Attempt {
    Found(MemberContact),
    Missing,
    Failed { retry: bool },
}

impl MemberClient {
    pub fn new() -> Result<Self> {
        let mut base = Url::parse(&setting("MEMBER_BASE_URL", "http://127.0.0.1:8080")?)?;
        ensure!(
            base.scheme() == "http" && base.host().is_some(),
            "회원 주소가 잘못되었습니다"
        );
        base.set_path("/");
        let connect_time = milliseconds("MEMBER_CONNECT_MS", 1000)?;
        let response_time = milliseconds("MEMBER_RESPONSE_MS", 3000)?;
        let window = limit("MEMBER_BREAKER_WINDOW", 20)? as usize;
        let minimum = limit("MEMBER_BREAKER_MINIMUM", 10)? as usize;
        let percent = limit("MEMBER_BREAKER_PERCENT", 50)? as usize;
        ensure!(
            minimum <= window && percent <= 100,
            "회원 조회 서킷 설정이 잘못되었습니다"
        );
        let retries = setting("MEMBER_RETRIES", "1")?.parse::<u32>()?.into();
        Ok(Self {
            base,
            sockets: Mutex::new(Vec::new()),
            connect_time,
            cache: Cache::builder()
                .max_capacity(limit("MEMBER_CACHE_MAX", 10_000)?)
                .time_to_live(milliseconds("MEMBER_CACHE_TTL_MS", 60_000)?)
                .build(),
            permits: Semaphore::new(limit("MEMBER_MAX_IN_FLIGHT", 50)? as usize),
            response_time,
            retries,
            retry_pause: milliseconds("MEMBER_RETRY_PAUSE_MS", 100)?,
            breaker: Mutex::new(Breaker::new(
                window,
                minimum,
                percent,
                milliseconds("MEMBER_BREAKER_SLOW_MS", 2000)?,
                milliseconds("MEMBER_BREAKER_OPEN_MS", 10_000)?,
                limit("MEMBER_BREAKER_TRIAL", 3)? as usize,
            )),
        })
    }

    async fn connection(&self) -> Option<SendRequest<Empty<Bytes>>> {
        {
            let mut sockets = self.sockets.lock().expect("회원 연결 풀 잠금");
            while let Some(sender) = sockets.pop() {
                if !sender.is_closed() {
                    return Some(sender);
                }
            }
        }
        timeout(self.connect_time, async {
            let host = self.base.host_str()?;
            let port = self.base.port_or_known_default()?;
            let stream = TcpStream::connect((host, port)).await.ok()?;
            let (sender, connection) = http1::handshake(TokioIo::new(stream)).await.ok()?;
            tokio::spawn(async {
                let _ = connection.await;
            });
            Some(sender)
        })
        .await
        .ok()
        .flatten()
    }

    async fn attempt(&self, id: i64, trace: &str) -> Attempt {
        let Some(mut connection) = self.connection().await else {
            return Attempt::Failed { retry: true };
        };
        let authority = &self.base[url::Position::BeforeHost..url::Position::AfterPort];
        let request = Request::get(format!("/api/v1/members/{id}"))
            .header(header::HOST, authority)
            .header("traceparent", trace)
            .body(Empty::new())
            .expect("회원 조회 요청");
        let response = timeout(self.response_time, async {
            let response = connection.send_request(request).await.map_err(|error| {
                error.is_closed() || error.is_incomplete_message() || error.is_timeout()
            })?;
            let status = response.status();
            let body = to_bytes(Body::new(response.into_body()), 1_048_576)
                .await
                .map_err(|_| status.is_server_error())?;
            Ok::<_, bool>((status, body))
        })
        .await;
        let (status, body) = match response {
            Ok(Ok(response)) => response,
            Ok(Err(retry)) => return Attempt::Failed { retry },
            Err(_) => return Attempt::Failed { retry: true },
        };
        if !connection.is_closed() {
            self.sockets
                .lock()
                .expect("회원 연결 풀 잠금")
                .push(connection);
        }
        if status.is_server_error() {
            return Attempt::Failed { retry: true };
        }
        if !matches!(status, StatusCode::OK | StatusCode::NOT_FOUND) {
            return Attempt::Failed { retry: false };
        }
        let Ok(reply) = serde_json::from_slice::<Reply>(&body) else {
            return Attempt::Failed { retry: false };
        };
        match (status, reply.success, reply.data, reply.error) {
            (StatusCode::OK, true, Some(body), None)
                if body.id == id && !body.phone_number.is_empty() =>
            {
                Attempt::Found(MemberContact {
                    phone_number: body.phone_number,
                })
            }
            (StatusCode::NOT_FOUND, false, None, Some(error))
                if error.code == "MEMBER_NOT_FOUND" =>
            {
                Attempt::Missing
            }
            _ => Attempt::Failed { retry: false },
        }
    }
}

#[async_trait]
impl MemberLookup for MemberClient {
    async fn lookup(&self, member: i64, traceparent: &str) -> Result<MemberContact, Error> {
        if let Some(contact) = self.cache.get(&member).await {
            return Ok(contact);
        }
        let (generation, permit) = {
            let mut breaker = self.breaker.lock().expect("서킷 잠금");
            let generation = breaker
                .allow(Instant::now())
                .ok_or(Error::MemberUnavailable)?;
            match self.permits.try_acquire() {
                Ok(permit) => (generation, permit),
                Err(_) => {
                    breaker.saturated(generation);
                    return Err(Error::MemberUnavailable);
                }
            }
        };
        let start = Instant::now();
        let mut remaining = self.retries;
        let result = loop {
            let response = self.attempt(member, traceparent).await;
            match response {
                Attempt::Found(contact) => break Ok(contact),
                Attempt::Missing => break Err(Error::MemberMissing),
                Attempt::Failed { retry: true } if remaining > 0 => {
                    remaining -= 1;
                    sleep(self.retry_pause).await;
                }
                Attempt::Failed { .. } => break Err(Error::MemberUnavailable),
            }
        };
        self.breaker.lock().expect("서킷 잠금").finish(
            generation,
            start,
            result
                .as_ref()
                .is_err_and(|error| *error != Error::MemberMissing),
        );
        drop(permit);
        if let Ok(contact) = &result {
            self.cache.insert(member, contact.clone()).await;
        }
        result
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use tokio::io::{AsyncReadExt, AsyncWriteExt};

    #[tokio::test]
    async fn slow_response_body_times_out_after_connecting() {
        let server = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let address = server.local_addr().unwrap();
        let server = tokio::spawn(async move {
            let (mut stream, _) = server.accept().await.unwrap();
            let mut request = [0; 2048];
            assert!(stream.read(&mut request).await.unwrap() > 0);
            stream
                .write_all(b"HTTP/1.1 200 OK\r\nContent-Length: 256\r\n\r\n{")
                .await
                .unwrap();
            tokio::time::sleep(Duration::from_secs(2)).await;
        });

        let mut client = MemberClient::new().unwrap();
        client.base = Url::parse(&format!("http://{address}")).unwrap();
        client.response_time = Duration::from_millis(60);
        client.retries = 0;
        let started = Instant::now();
        let result = client
            .lookup(1, "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01")
            .await;
        assert!(matches!(result, Err(Error::MemberUnavailable)));
        assert!(started.elapsed() < Duration::from_secs(1));
        server.abort();
    }
}
