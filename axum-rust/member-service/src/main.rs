mod mysql;
mod routes;

use anyhow::Result;
use common::{db::Database, http};
use tokio_util::task::TaskTracker;

const SERVICE: &str = "member-service";
const OPENAPI: &str = include_str!("../../../docs/api/member.yaml");

#[tokio::main]
async fn main() -> Result<()> {
    http::init_logs(SERVICE);
    let db = Database::open("member", &sqlx::migrate!()).await?;
    let requests = TaskTracker::new();
    let router = http::api(
        routes::router(mysql::MySqlMembers(db.clone())),
        SERVICE,
        routes::ROUTES,
        requests.clone(),
        "name,phoneNumber",
    )?
    .merge(http::operations(db.clone(), OPENAPI));
    common::serve(router, db, requests, TaskTracker::new()).await
}
