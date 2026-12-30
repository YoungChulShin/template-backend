use anyhow::Result;
use async_trait::async_trait;
use commerce_core::{Amount, Error, OrderKeys, Product, ProductCache, SaleStatus};
use common::{limit, milliseconds, setting};
use redis::{Client, Cmd, FromRedisValue, RedisResult, aio::MultiplexedConnection};
use serde::{Deserialize, Serialize};
use serde_json::Number;
use std::{sync::Arc, time::Duration};
use tokio::{sync::Mutex, time::timeout};

pub struct RedisStore {
    client: Client,
    connection: Mutex<Option<Arc<MultiplexedConnection>>>,
    connect_time: Duration,
    command_time: Duration,
    product_ttl: u64,
    key_ttl: u64,
}

#[derive(Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
struct ProductJson {
    id: i64,
    name: String,
    price: Number,
    stock_quantity: i32,
    sale_status: String,
}

impl RedisStore {
    pub fn new() -> Result<Self> {
        let address = setting("REDIS_URL", "redis://127.0.0.1:16379/0")?;
        let client =
            Client::open(address).map_err(|_| anyhow::anyhow!("Redis 주소가 잘못되었습니다"))?;
        Ok(Self {
            client,
            connection: Mutex::new(None),
            connect_time: milliseconds("REDIS_CONNECT_MS", 500)?,
            command_time: milliseconds("REDIS_COMMAND_MS", 300)?,
            product_ttl: limit("PRODUCT_CACHE_TTL_SECONDS", 60)?,
            key_ttl: limit("ORDER_KEY_TTL_SECONDS", 60)?,
        })
    }

    async fn command<T: FromRedisValue>(&self, command: &Cmd) -> RedisResult<T> {
        let connection = timeout(self.connect_time, async {
            let mut slot = self.connection.lock().await;
            if let Some(connection) = slot.as_ref() {
                return Ok::<_, redis::RedisError>(connection.clone());
            }
            let connection = Arc::new(self.client.get_multiplexed_async_connection().await?);
            *slot = Some(connection.clone());
            Ok(connection)
        })
        .await
        .map_err(|_| std::io::Error::from(std::io::ErrorKind::TimedOut))??;
        let mut handle = (*connection).clone();
        let result = timeout(self.command_time, command.query_async(&mut handle))
            .await
            .unwrap_or_else(|_| Err(std::io::Error::from(std::io::ErrorKind::TimedOut).into()));
        if result.as_ref().is_err_and(|error| error.is_io_error()) {
            let mut slot = self.connection.lock().await;
            if slot
                .as_ref()
                .is_some_and(|current| Arc::ptr_eq(current, &connection))
            {
                *slot = None;
            }
        }
        result
    }
}

fn product_key(id: i64) -> String {
    format!("commerce:cache:productDetail:{id}")
}
fn order_key(member: i64, key: &str) -> String {
    format!("commerce:order:idempotency:{member}:{key}")
}

#[async_trait]
impl ProductCache for RedisStore {
    async fn get(&self, id: i64) -> Option<Product> {
        let bytes = self
            .command::<Option<Vec<u8>>>(redis::cmd("GET").arg(product_key(id)))
            .await
            .inspect_err(|_| tracing::warn!("상품 캐시를 읽지 못해 DB에서 조회합니다"))
            .ok()??;
        let product: ProductJson = serde_json::from_slice(&bytes).ok()?;
        if product.id != id
            || product.stock_quantity < 0
            || commerce_core::product_name(&product.name).is_err()
        {
            return None;
        }
        Some(Product {
            id,
            name: product.name,
            price: Amount::price(&product.price.to_string()).ok()?,
            stock: product.stock_quantity,
            status: SaleStatus::parse(&product.sale_status)?,
        })
    }

    async fn put(&self, product: &Product) {
        let bytes = serde_json::to_vec(&ProductJson {
            id: product.id,
            name: product.name.clone(),
            price: product.price.to_string().parse().expect("정확한 금액"),
            stock_quantity: product.stock,
            sale_status: product.status.as_str().into(),
        })
        .expect("상품 JSON");
        if self
            .command::<()>(
                redis::cmd("SET")
                    .arg(product_key(product.id))
                    .arg(bytes)
                    .arg("EX")
                    .arg(self.product_ttl),
            )
            .await
            .is_err()
        {
            tracing::warn!(product_id = product.id, "상품 캐시를 저장하지 못했습니다");
        }
    }

    async fn invalidate(&self, id: i64) {
        if self
            .command::<()>(redis::cmd("DEL").arg(product_key(id)))
            .await
            .is_err()
        {
            tracing::warn!(product_id = id, "상품 캐시를 지우지 못했습니다");
        }
    }
}

#[async_trait]
impl OrderKeys for RedisStore {
    async fn reserve(&self, member: i64, key: &str, owner: &str) -> Result<(), Error> {
        match self
            .command::<Option<String>>(
                redis::cmd("SET")
                    .arg(order_key(member, key))
                    .arg(owner)
                    .arg("NX")
                    .arg("EX")
                    .arg(self.key_ttl),
            )
            .await
        {
            Ok(Some(_)) => Ok(()),
            Ok(None) => Err(Error::DuplicateOrder),
            Err(_) => {
                self.release(member, key, owner).await;
                Err(Error::IdempotencyUnavailable)
            }
        }
    }

    async fn release(&self, member: i64, key: &str, owner: &str) {
        const RELEASE: &str = "if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) end return 0";
        if self
            .command::<i32>(
                redis::cmd("EVAL")
                    .arg(RELEASE)
                    .arg(1)
                    .arg(order_key(member, key))
                    .arg(owner),
            )
            .await
            .is_err()
        {
            tracing::warn!("중복 주문 확인 키를 지우지 못했습니다");
        }
    }
}
