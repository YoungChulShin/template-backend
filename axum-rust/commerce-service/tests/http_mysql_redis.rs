#[path = "../../tests/support.rs"]
mod support;

use axum::{Json, Router, extract::Path, http::HeaderMap, routing::get};
use reqwest::{Client, Response};
use serde_json::{Value, json};
use std::sync::{
    Arc,
    atomic::{AtomicUsize, Ordering},
};
use testcontainers::{
    GenericImage, ImageExt,
    core::{IntoContainerPort, Mount, WaitFor},
    runners::AsyncRunner,
};

async fn body(response: Response, status: u16) -> Value {
    let actual = response.status();
    let value: Value = response.json().await.unwrap();
    assert_eq!(actual, status, "{value}");
    value
}

#[tokio::test]
async fn commerce_http_uses_mysql_redis_and_member_port() {
    let (_mysql, address, db) = support::mysql("commerce").await;
    let redis = GenericImage::new("redis", "8-alpine")
        .with_exposed_port(6379.tcp())
        .with_wait_for(WaitFor::message_on_stdout("Ready to accept connections"))
        .with_mount(Mount::tmpfs_mount("/data"))
        .with_mapped_port(support::free_port(), 6379.tcp())
        .start()
        .await
        .unwrap();
    let redis_host = redis.get_host().await.unwrap();
    let redis_port = redis.get_host_port_ipv4(6379).await.unwrap();
    let redis_url = format!("redis://{redis_host}:{redis_port}/0");
    let redis_client = redis::Client::open(redis_url.as_str()).unwrap();
    let mut connection = tokio::time::timeout(std::time::Duration::from_secs(10), async {
        loop {
            if let Ok(connection) = redis_client.get_multiplexed_async_connection().await {
                break connection;
            }
            tokio::time::sleep(std::time::Duration::from_millis(100)).await;
        }
    })
    .await
    .expect("Redis 연결 확인");

    let member = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
    let member_url = format!("http://{}", member.local_addr().unwrap());
    let attempts = Arc::new(AtomicUsize::new(0));
    let count = attempts.clone();
    let app = Router::new().route(
        "/api/v1/members/{id}",
        get(move |Path(id): Path<i64>, headers: HeaderMap| {
            let count = count.clone();
            async move {
                assert!(headers.get("traceparent").is_some());
                let attempt = count.fetch_add(1, Ordering::Relaxed);
                let status = if attempt == 0 {
                    axum::http::StatusCode::SERVICE_UNAVAILABLE
                } else {
                    axum::http::StatusCode::OK
                };
                (
                    status,
                    Json(
                        json!({"success":true,"data":{"id":id,"phoneNumber":"00123"},"error":null}),
                    ),
                )
            }
        }),
    );
    let mock = tokio::spawn(async {
        axum::serve(member, app).await.unwrap();
    });
    let server = support::Server::start(
        env!("CARGO_BIN_EXE_commerce-service"),
        &address,
        &[("MEMBER_BASE_URL", &member_url), ("REDIS_URL", &redis_url)],
    )
    .await;
    assert_ne!(server.addr.port(), 0);
    let client = Client::new();
    let base = format!("{}/api/v1", server.url);

    let sentinel_url = format!("{base}/admin/products");
    let sentinel = body(
        client
            .post(&sentinel_url)
            .json(&json!({"name":"장애 확인","price":1,"stockQuantity":1}))
            .send()
            .await
            .unwrap(),
        201,
    )
    .await;
    let sentinel_id = sentinel["data"]["id"].as_i64().unwrap();
    let create = body(
        client
            .post(format!("{base}/admin/products"))
            .header("content-type", "application/json")
            .body(r#"{"name":"컵","price":99999999999999999.99,"stockQuantity":5}"#)
            .send()
            .await
            .unwrap(),
        201,
    )
    .await;
    let product = create["data"]["id"].as_i64().unwrap();
    let create_url = format!("{base}/admin/products");
    let invalid = client
        .post(&create_url)
        .header("content-type", "application/json")
        .body(r#"{"name":"컵","price":1,"stockQuantity":1e0}"#)
        .send()
        .await
        .unwrap();
    body(invalid, 400).await;
    let detail = format!("{base}/products/{product}");
    let initial = body(client.get(&detail).send().await.unwrap(), 200).await;
    assert_eq!(initial["data"]["price"].to_string(), "99999999999999999.99");
    let cache_key = format!("commerce:cache:productDetail:{product}");
    let cached: Option<String> = redis::cmd("GET")
        .arg(&cache_key)
        .query_async(&mut connection)
        .await
        .unwrap();
    assert!(cached.is_some());

    redis::cmd("SET")
        .arg(&cache_key)
        .arg(r#"{"id":0,"price":1}"#)
        .query_async::<()>(&mut connection)
        .await
        .unwrap();
    let recovered = body(client.get(&detail).send().await.unwrap(), 200).await;
    assert_eq!(recovered["data"]["stockQuantity"], 5);

    let stale =
        json!({"id":product,"name":"컵","price":0,"stockQuantity":0,"saleStatus":"STOPPED"});
    redis::cmd("SET")
        .arg(&cache_key)
        .arg(stale.to_string())
        .query_async::<()>(&mut connection)
        .await
        .unwrap();

    let order_url = format!("{base}/orders");
    let order = || {
        client.post(&order_url).header("user-id", "1").header("idempotency-key", "first")
        .json(&json!({"items": [{"productId":product,"quantity":2},{"productId":product,"quantity":1}]})).send()
    };
    let (first, second) = tokio::join!(order(), order());
    let first = first.unwrap();
    let second = second.unwrap();
    let (created, conflict) = if first.status() == 201 {
        (first, second)
    } else {
        (second, first)
    };
    let id = body(created, 201).await["data"]["orderId"]
        .as_i64()
        .unwrap();
    assert_eq!(
        body(conflict, 409).await["error"]["code"],
        "ORDER_REQUEST_DUPLICATED"
    );
    assert_eq!(attempts.load(Ordering::Relaxed), 2);

    let detail_order = body(
        client
            .get(format!("{order_url}/{id}"))
            .header("user-id", "1")
            .send()
            .await
            .unwrap(),
        200,
    )
    .await;
    assert_eq!(
        detail_order["data"]["totalAmount"].to_string(),
        "299999999999999999.97"
    );
    assert_eq!(detail_order["data"]["items"].as_array().unwrap().len(), 2);
    let page = body(
        client
            .get(&order_url)
            .header("user-id", "1")
            .send()
            .await
            .unwrap(),
        200,
    )
    .await;
    assert_eq!(page["data"]["content"][0]["orderId"], id);
    assert_eq!(
        page["data"]["content"][0]["totalAmount"].to_string(),
        "299999999999999999.97"
    );
    let admin_page = body(
        client
            .get(format!("{base}/admin/orders"))
            .send()
            .await
            .unwrap(),
        200,
    )
    .await;
    assert_eq!(admin_page["data"]["content"][0]["memberId"], 1);
    assert_eq!(
        body(client.get(&detail).send().await.unwrap(), 200).await["data"]["stockQuantity"],
        2
    );

    let rejected = client.post(&order_url).header("user-id", "1").header("idempotency-key", "rollback")
        .json(&json!({"items": [{"productId":sentinel_id,"quantity":1},{"productId":product,"quantity":3}]}))
        .send().await.unwrap();
    assert_eq!(
        body(rejected, 409).await["error"]["code"],
        "INSUFFICIENT_STOCK"
    );
    let no_orders: i64 = sqlx::query_scalar("SELECT CAST(COUNT(*) AS SIGNED) FROM orders")
        .fetch_one(&db)
        .await
        .unwrap();
    assert_eq!(no_orders, 1);
    let unchanged: i32 = sqlx::query_scalar("SELECT stock_quantity FROM products WHERE id = ?")
        .bind(sentinel_id)
        .fetch_one(&db)
        .await
        .unwrap();
    assert_eq!(unchanged, 1);
    let reservation: Option<String> = redis::cmd("GET")
        .arg("commerce:order:idempotency:1:rollback")
        .query_async(&mut connection)
        .await
        .unwrap();
    assert!(reservation.is_none());

    let delete = client
        .delete(format!("{base}/admin/products/{product}"))
        .send()
        .await
        .unwrap();
    body(delete, 200).await;
    let cancel_url = format!("{order_url}/{id}/cancel");
    let cancel = || client.post(&cancel_url).header("user-id", "1").send();
    let (first, second) = tokio::join!(cancel(), cancel());
    let first = first.unwrap();
    let second = second.unwrap();
    let (success, conflict) = if first.status() == 200 {
        (first, second)
    } else {
        (second, first)
    };
    body(success, 200).await;
    body(conflict, 409).await;
    let stock: i32 = sqlx::query_scalar("SELECT stock_quantity FROM products WHERE id = ?")
        .bind(product)
        .fetch_one(&db)
        .await
        .unwrap();
    assert_eq!(stock, 5);
    body(client.get(&detail).send().await.unwrap(), 404).await;
    body(
        client
            .get(format!("{order_url}/{id}"))
            .header("user-id", "2")
            .send()
            .await
            .unwrap(),
        404,
    )
    .await;
    assert_eq!(attempts.load(Ordering::Relaxed), 2);
    let sentinel_admin = format!("{base}/admin/products/{sentinel_id}");
    let updated = client
        .patch(&sentinel_admin)
        .json(&json!({"name":"상태 테스트", "price": 12.50}))
        .send()
        .await
        .unwrap();
    assert_eq!(
        body(updated, 200).await["data"]["price"].to_string(),
        "12.50"
    );
    for (action, status) in [("stop-sale", "STOPPED"), ("resume-sale", "ON_SALE")] {
        body(
            client
                .post(format!("{sentinel_admin}/{action}"))
                .send()
                .await
                .unwrap(),
            200,
        )
        .await;
        let listed = body(
            client
                .get(format!("{base}/products?saleStatus={status}&size=1"))
                .send()
                .await
                .unwrap(),
            200,
        )
        .await;
        assert_eq!(listed["data"]["content"][0]["id"], sentinel_id);
    }

    let next = client
        .post(&order_url)
        .header("user-id", "1")
        .header("idempotency-key", "lifecycle")
        .json(&json!({"items": [{"productId": sentinel_id, "quantity": 1}]}))
        .send()
        .await
        .unwrap();
    let next_id = body(next, 201).await["data"]["orderId"].as_i64().unwrap();
    let next_admin = format!("{base}/admin/orders/{next_id}");
    for (action, status) in [("ship", "SHIPPING"), ("deliver", "DELIVERED")] {
        body(
            client
                .post(format!("{next_admin}/{action}"))
                .send()
                .await
                .unwrap(),
            200,
        )
        .await;
        let order = body(client.get(&next_admin).send().await.unwrap(), 200).await;
        assert_eq!(order["data"]["status"], status);
        assert_eq!(order["data"]["items"][0]["productName"], "상태 테스트");
    }

    let scarce = client
        .post(&create_url)
        .json(&json!({"name":"동시 주문","price":10,"stockQuantity":3}))
        .send()
        .await
        .unwrap();
    let scarce_id = body(scarce, 201).await["data"]["id"].as_i64().unwrap();
    let mut orders = tokio::task::JoinSet::new();
    for index in 0..8 {
        let client = client.clone();
        let order_url = order_url.clone();
        orders.spawn(async move {
            client
                .post(order_url)
                .header("user-id", "1")
                .header("idempotency-key", format!("stock-{index}"))
                .json(&json!({"items": [{"productId": scarce_id, "quantity": 1}]}))
                .send()
                .await
                .unwrap()
        });
    }
    let mut created_count = 0;
    while let Some(response) = orders.join_next().await {
        let response = response.unwrap();
        if response.status() == 201 {
            created_count += 1;
        } else {
            assert_eq!(
                body(response, 409).await["error"]["code"],
                "INSUFFICIENT_STOCK"
            );
        }
    }
    assert_eq!(created_count, 3);
    let scarce_stock: i32 = sqlx::query_scalar("SELECT stock_quantity FROM products WHERE id = ?")
        .bind(scarce_id)
        .fetch_one(&db)
        .await
        .unwrap();
    assert_eq!(scarce_stock, 0);

    redis.stop_with_timeout(Some(5)).await.unwrap();
    let redis_failure = std::time::Instant::now();
    assert_eq!(
        body(
            client
                .get(format!("{base}/products/{sentinel_id}"))
                .send()
                .await
                .unwrap(),
            200
        )
        .await["data"]["stockQuantity"],
        0
    );
    assert!(redis_failure.elapsed() < std::time::Duration::from_secs(1));
    let unavailable = client
        .post(&order_url)
        .header("user-id", "1")
        .header("idempotency-key", "redis-down")
        .json(&json!({"items": [{"productId": sentinel_id, "quantity": 1}]}))
        .send()
        .await
        .unwrap();
    assert_eq!(
        body(unavailable, 503).await["error"]["code"],
        "ORDER_IDEMPOTENCY_UNAVAILABLE"
    );
    mock.abort();
}
