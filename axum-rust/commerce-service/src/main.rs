mod member_client;
mod mysql;
mod notifications;
mod redis_store;
mod routes;

use anyhow::Result;
use commerce_core::Commerce;
use common::{db::Database, http};
use std::sync::Arc;
use tokio_util::task::TaskTracker;

const SERVICE: &str = "commerce-service";
const OPENAPI: &str = include_str!("../../../docs/api/commerce.yaml");

#[tokio::main]
async fn main() -> Result<()> {
    http::init_logs(SERVICE);
    let db = Database::open("commerce", &sqlx::migrate!()).await?;
    let requests = TaskTracker::new();
    let background = TaskTracker::new();
    let redis = Arc::new(redis_store::RedisStore::new()?);
    let members = Arc::new(member_client::MemberClient::new()?);
    let app = Commerce {
        store: Arc::new(mysql::MySqlShop(db.clone())),
        products: redis.clone(),
        keys: redis,
        members: members.clone(),
        notifications: Arc::new(notifications::DummyNotifications::new(
            members,
            background.clone(),
        )?),
    };
    let router = http::api(
        routes::router(app),
        SERVICE,
        routes::ROUTES,
        requests.clone(),
        "",
    )?
    .merge(http::operations(db.clone(), OPENAPI));
    common::serve(router, db, requests, background).await
}
