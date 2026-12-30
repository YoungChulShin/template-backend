#[path = "../../tests/support.rs"]
mod support;

use reqwest::{Client, StatusCode};
use serde_json::{Value, json};
use std::{
    io::Read,
    time::{Duration, Instant},
};
use tokio::{
    io::{AsyncReadExt, AsyncWriteExt},
    net::TcpStream,
};

#[tokio::test]
async fn member_http_uses_mysql_and_rejects_large_reads() {
    let (mysql, address, db) = support::mysql("member").await;
    let mut server = support::Server::start(
        env!("CARGO_BIN_EXE_member-service"),
        &address,
        &[
            ("HTTP_MAX_BODY_BYTES", "1024"),
            ("DB_TRANSACTION_MS", "500"),
            ("DB_ACQUIRE_MS", "300"),
            ("DB_WRITER_MAX", "1"),
        ],
    )
    .await;
    let client = Client::new();
    let register = format!("{}/api/v1/members", server.url);
    let input = json!({"name": " 개인정보 ", "phoneNumber": "-010-777-", "gender": "FEMALE"});
    let (first, second) = tokio::join!(
        client.post(&register).json(&input).send(),
        client.post(&register).json(&input).send(),
    );
    let first = first.unwrap();
    let second = second.unwrap();
    let (created, conflict) = if first.status() == StatusCode::CREATED {
        (first, second)
    } else {
        (second, first)
    };
    assert_eq!(created.status(), 201);
    assert_eq!(conflict.status(), 409);
    assert_eq!(
        conflict.json::<Value>().await.unwrap()["error"]["code"],
        "DUPLICATE_PHONE_NUMBER"
    );
    let member = created.json::<Value>().await.unwrap()["data"]["id"]
        .as_i64()
        .unwrap();
    let read = format!("{register}/{member}");
    let row: (String, String) =
        sqlx::query_as("SELECT name, phone_number FROM members WHERE id = ?")
            .bind(member)
            .fetch_one(&db)
            .await
            .unwrap();
    assert_eq!(row, (" 개인정보 ".into(), "010777".into()));
    let times: (
        chrono::NaiveDateTime,
        chrono::NaiveDateTime,
        chrono::NaiveDateTime,
    ) = sqlx::query_as("SELECT registered_at, created_at, updated_at FROM members WHERE id = ?")
        .bind(member)
        .fetch_one(&db)
        .await
        .unwrap();
    assert_eq!(times.0, times.1);
    assert_eq!(times.1, times.2);
    let success = client
        .get(&read)
        .body(vec![b'x'; 1024])
        .send()
        .await
        .unwrap();
    assert_eq!(success.status(), 200);
    assert_eq!(
        success.json::<Value>().await.unwrap()["data"]["phoneNumber"],
        "010777"
    );
    let rejected = client
        .get(&read)
        .body(vec![b'x'; 1025])
        .send()
        .await
        .unwrap();
    assert_eq!(rejected.status(), 413);
    assert_eq!(
        rejected.json::<Value>().await.unwrap()["error"]["code"],
        "INVALID_REQUEST"
    );

    let mut socket = TcpStream::connect(server.addr).await.unwrap();
    let request = format!(
        "GET /api/v1/members/{member} HTTP/1.1\r\nHost: {}\r\nConnection: close\r\nTransfer-Encoding: chunked\r\n\r\n401\r\n{}\r\n0\r\n\r\n",
        server.addr,
        "x".repeat(1025)
    );
    socket.write_all(request.as_bytes()).await.unwrap();
    let mut response = String::new();
    socket.read_to_string(&mut response).await.unwrap();
    assert!(response.starts_with("HTTP/1.1 413"), "{response}");
    assert!(response.contains("INVALID_REQUEST"));

    let invalid = client
        .post(&register)
        .header("content-type", "application/json")
        .body(r#"{"name":"x","phoneNumber":"123","gender":"MALE","extra":{"key":1,"key":2}}"#)
        .send()
        .await
        .unwrap();
    assert_eq!(invalid.status(), 400);
    let exact_trace = "4bf92f3577b34da6a3ce929d0e0e4736";
    let absent = client
        .get(format!("{register}/0"))
        .header(
            "traceparent",
            format!("00-{exact_trace}-00f067aa0ba902b7-01"),
        )
        .send()
        .await
        .unwrap();
    assert_eq!(absent.status(), 400);
    assert_eq!(absent.headers()["trace-id"], exact_trace);
    let missing = client
        .get(format!("{}/api/v1/회원-비공개", server.url))
        .send()
        .await
        .unwrap();
    assert_eq!(missing.status(), 404);
    let missing_trace = missing.headers()["trace-id"].to_str().unwrap().to_owned();
    let wrong = client.put(&register).send().await.unwrap();
    assert_eq!(wrong.status(), 405);
    assert!(wrong.headers()["allow"].to_str().unwrap().contains("POST"));

    let mut locker = db.acquire().await.unwrap();
    sqlx::raw_sql("LOCK TABLES members WRITE")
        .execute(&mut *locker)
        .await
        .unwrap();
    let start = Instant::now();
    let blocked = tokio::spawn({
        let client = client.clone();
        let register = register.clone();
        async move {
            client
                .post(register)
                .json(&json!({"name":"새 회원","phoneNumber":"1234","gender":"MALE"}))
                .send()
                .await
                .unwrap()
        }
    });
    wait_for_insert(&db).await;
    let crowded = client
        .post(&register)
        .json(&json!({"name":"대기 회원","phoneNumber":"1235","gender":"MALE"}))
        .send()
        .await
        .unwrap();
    assert_eq!(crowded.status(), 503);
    assert_eq!(blocked.await.unwrap().status(), 503);
    assert!(start.elapsed() < Duration::from_secs(3));
    let pending: i64 = sqlx::query_scalar("SELECT CAST(COUNT(*) AS SIGNED) FROM information_schema.processlist WHERE INFO LIKE 'INSERT INTO members %'").fetch_one(&db).await.unwrap();
    assert_eq!(pending, 0);
    sqlx::raw_sql("UNLOCK TABLES")
        .execute(&mut *locker)
        .await
        .unwrap();
    assert_eq!(
        client
            .post(&register)
            .json(&json!({"name":"새 회원","phoneNumber":"1234","gender":"MALE"}))
            .send()
            .await
            .unwrap()
            .status(),
        201
    );
    assert_eq!(
        client
            .post(format!("{register}/login"))
            .json(&json!({"phoneNumber":"0-10777"}))
            .send()
            .await
            .unwrap()
            .status(),
        200
    );
    assert_eq!(
        client
            .get(format!("{}/actuator/health", server.url))
            .send()
            .await
            .unwrap()
            .status(),
        200
    );

    sqlx::raw_sql("LOCK TABLES members WRITE")
        .execute(&mut *locker)
        .await
        .unwrap();
    let mut disconnected = TcpStream::connect(server.addr).await.unwrap();
    let payload = r#"{"name":"연결 확인","phoneNumber":"9999","gender":"MALE"}"#;
    let request = format!(
        "POST /api/v1/members HTTP/1.1\r\nHost: {}\r\nContent-Type: application/json\r\nContent-Length: {}\r\n\r\n{payload}",
        server.addr,
        payload.len()
    );
    disconnected.write_all(request.as_bytes()).await.unwrap();
    wait_for_insert(&db).await;
    drop(disconnected);
    sqlx::raw_sql("UNLOCK TABLES")
        .execute(&mut *locker)
        .await
        .unwrap();
    tokio::time::timeout(Duration::from_secs(2), async {
        loop {
            let registered: Option<i64> =
                sqlx::query_scalar("SELECT id FROM members WHERE phone_number = '9999'")
                    .fetch_optional(&db)
                    .await
                    .unwrap();
            if registered.is_some() {
                break;
            }
            tokio::time::sleep(Duration::from_millis(15)).await;
        }
    })
    .await
    .expect("연결이 끊긴 가입도 저장된다");

    mysql.stop_with_timeout(Some(10)).await.unwrap();
    for suffix in ["liveness", "readiness"] {
        let status = client
            .get(format!("{}/actuator/health/{suffix}", server.url))
            .send()
            .await
            .unwrap();
        assert_eq!(status.status(), 200);
    }
    let down = client
        .get(format!("{}/actuator/health", server.url))
        .send()
        .await
        .unwrap();
    assert_eq!(down.status(), 503);
    assert_eq!(
        down.json::<Value>().await.unwrap(),
        json!({"status": "DOWN"})
    );
    mysql.start().await.unwrap();
    tokio::time::timeout(Duration::from_secs(25), async {
        loop {
            if client
                .get(format!("{}/actuator/health", server.url))
                .send()
                .await
                .is_ok_and(|response| response.status().is_success())
            {
                break;
            }
            tokio::time::sleep(Duration::from_millis(100)).await;
        }
    })
    .await
    .expect("DB를 다시 시작하면 서비스가 회복된다");

    sqlx::migrate!().run(&db).await.unwrap();
    let mut blocker = db.acquire().await.unwrap();
    sqlx::raw_sql("LOCK TABLES members WRITE")
        .execute(&mut *blocker)
        .await
        .unwrap();
    let finishing = tokio::spawn({
        let register = register.clone();
        async move {
            Client::new()
                .post(register)
                .json(&json!({"name":"종료 확인","phoneNumber":"9998","gender":"MALE"}))
                .send()
                .await
                .unwrap()
        }
    });
    wait_for_insert(&db).await;
    assert!(
        std::process::Command::new("kill")
            .arg("-TERM")
            .arg(server.child.id().to_string())
            .status()
            .unwrap()
            .success()
    );
    sqlx::raw_sql("UNLOCK TABLES")
        .execute(&mut *blocker)
        .await
        .unwrap();
    assert_eq!(finishing.await.unwrap().status(), 201);
    assert!(server.child.wait().unwrap().success());
    let mut logs = String::new();
    server
        .child
        .stdout
        .take()
        .unwrap()
        .read_to_string(&mut logs)
        .unwrap();
    assert!(!logs.contains("개인정보"));
    assert!(!logs.contains("010777"));
    assert!(logs.contains("***"));
    let records: Vec<Value> = logs
        .lines()
        .map(|line| serde_json::from_str(line).unwrap())
        .collect();
    let missing_logs: Vec<_> = records
        .iter()
        .filter(|row| row["trace_id"] == missing_trace)
        .collect();
    assert_eq!(missing_logs.len(), 2);
    for record in missing_logs {
        assert_eq!(record["url_path"], "/api/**");
        assert!(record.get("url_pattern").is_none());
        for required in [
            "@timestamp",
            "level",
            "message",
            "service",
            "trace_id",
            "span_id",
        ] {
            assert!(record[required].is_string(), "{required}");
        }
    }
    assert!(logs.contains(exact_trace));
}

async fn wait_for_insert(db: &sqlx::MySqlPool) {
    tokio::time::timeout(Duration::from_millis(400), async {
        loop {
            let active: i64 = sqlx::query_scalar("SELECT CAST(COUNT(*) AS SIGNED) FROM information_schema.processlist WHERE INFO LIKE 'INSERT INTO members %'").fetch_one(db).await.unwrap();
            if active > 0 { break; }
            tokio::time::sleep(Duration::from_millis(10)).await;
        }
    }).await.expect("INSERT가 잠길 때까지 기다린다");
}

#[tokio::test]
async fn writes_and_reads_use_separate_databases() {
    let (_writer, writer_address, writer) = support::mysql("member").await;
    let (_reader, reader_address, reader) = support::mysql("member").await;
    sqlx::migrate!().run(&reader).await.unwrap();
    let server = support::Server::start(
        env!("CARGO_BIN_EXE_member-service"),
        &writer_address,
        &[("DB_READER_URL", &reader_address)],
    )
    .await;
    assert_ne!(server.addr.port(), 0);
    let client = Client::new();
    let endpoint = format!("{}/api/v1/members", server.url);
    let created = client
        .post(&endpoint)
        .json(&json!({"name":"writer","phoneNumber":"123","gender":"MALE"}))
        .send()
        .await
        .unwrap();
    assert_eq!(created.status(), 201);
    let id = created.json::<Value>().await.unwrap()["data"]["id"]
        .as_i64()
        .unwrap();
    let name: String = sqlx::query_scalar("SELECT name FROM members WHERE id = ?")
        .bind(id)
        .fetch_one(&writer)
        .await
        .unwrap();
    assert_eq!(name, "writer");
    let path = format!("{endpoint}/{id}");
    assert_eq!(client.get(&path).send().await.unwrap().status(), 404);
    sqlx::query("INSERT INTO members (id, name, phone_number, gender, registered_at, created_at, updated_at)
        VALUES (?, 'reader', '123', 'MALE', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))")
        .bind(id).execute(&reader).await.unwrap();
    let response = client.get(&path).send().await.unwrap();
    assert_eq!(response.status(), 200);
    assert_eq!(
        response.json::<Value>().await.unwrap()["data"]["name"],
        "reader"
    );

    sqlx::raw_sql("ALTER TABLE members DROP COLUMN registered_at")
        .execute(&reader)
        .await
        .unwrap();
    let failure = client.get(&path).send().await.unwrap();
    assert_eq!(failure.status(), 500);
    let failure = failure.json::<Value>().await.unwrap();
    assert_eq!(failure["error"]["code"], "INTERNAL_ERROR");
    assert!(!failure.to_string().contains("registered_at"));

    let result = std::process::Command::new(env!("CARGO_BIN_EXE_member-service"))
        .env("DB_WRITER_URL", &writer_address)
        .env("HTTP_MAX_IN_FLIGHT", "0")
        .output()
        .unwrap();
    assert!(!result.status.success());
    assert!(String::from_utf8_lossy(&result.stderr).contains("HTTP_MAX_IN_FLIGHT"));

    let result = std::process::Command::new(env!("CARGO_BIN_EXE_member-service"))
        .env("DB_WRITER_URL", "mysql://nobody@127.0.0.1:1/member")
        .env("DB_CONNECT_MS", "150")
        .output()
        .unwrap();
    assert!(!result.status.success());
}
