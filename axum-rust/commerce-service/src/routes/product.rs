use super::{App, Params, Query, Reply, amount, error, path_id};
use axum::{
    Extension,
    extract::{RawQuery, State},
};
use commerce_core::{self as domain, Amount, Product, ProductChange, ProductPage, SaleStatus};
use common::http::{self, Error};
use serde::Deserialize;
use serde_json::{Value, json};

fn product_json(product: Product) -> Value {
    json!({"id": product.id, "name": product.name, "price": amount(product.price), "stockQuantity": product.stock, "saleStatus": product.status.as_str()})
}

pub(super) async fn product(State(app): App, params: Params) -> Reply {
    Ok(http::ok(product_json(
        app.product(path_id(params)?).await.map_err(error)?,
    )))
}

pub(super) async fn products(State(app): App, RawQuery(raw): RawQuery) -> Reply {
    let query = Query::new(raw);
    let size = query.size()?;
    let status = query
        .get("saleStatus")
        .map(|s| SaleStatus::parse(s).ok_or(Error::Invalid))
        .transpose()?;
    let after = query.get("lastProductId").map(http::id).transpose()?;
    let mut rows = app
        .store
        .products(ProductPage {
            after,
            status,
            size,
        })
        .await
        .map_err(error)?;
    let has_next = rows.len() > size as usize;
    rows.truncate(size as usize);
    let content = rows.into_iter().map(product_json).collect::<Vec<_>>();
    Ok(http::ok(json!({"content": content, "hasNext": has_next})))
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Registration {
    name: String,
    stock_quantity: i32,
}
#[derive(Deserialize)]
struct Update {
    name: String,
}

fn request_price(value: &Value) -> Result<Amount, Error> {
    let price = value
        .get("price")
        .and_then(Value::as_number)
        .ok_or(Error::Invalid)?;
    Amount::price(&price.to_string()).map_err(error)
}

pub(super) async fn register(State(app): App, Extension(value): Extension<Value>) -> Reply {
    let price = request_price(&value)?;
    let request: Registration = http::parse(value)?;
    domain::product_name(&request.name).map_err(error)?;
    if request.stock_quantity < 0 {
        return Err(Error::Invalid);
    }
    let id = app
        .store
        .create_product(request.name, price, request.stock_quantity)
        .await
        .map_err(error)?;
    Ok(http::created(json!({"id": id})))
}

pub(super) async fn update(
    State(app): App,
    params: Params,
    Extension(value): Extension<Value>,
) -> Reply {
    let id = path_id(params)?;
    let price = request_price(&value)?;
    let request: Update = http::parse(value)?;
    domain::product_name(&request.name).map_err(error)?;
    app.change_product(
        id,
        ProductChange::Info {
            name: request.name.clone(),
            price,
        },
    )
    .await
    .map_err(error)?;
    Ok(http::ok(
        json!({"id": id, "name": request.name, "price": amount(price)}),
    ))
}

pub(super) async fn delete(State(app): App, params: Params) -> Reply {
    app.change_product(path_id(params)?, ProductChange::Delete)
        .await
        .map_err(error)?;
    Ok(http::ok(Value::Null))
}

pub(super) async fn stop(State(app): App, params: Params) -> Reply {
    app.change_product(path_id(params)?, ProductChange::Sale(SaleStatus::Stopped))
        .await
        .map_err(error)?;
    Ok(http::ok(Value::Null))
}
pub(super) async fn resume(State(app): App, params: Params) -> Reply {
    app.change_product(path_id(params)?, ProductChange::Sale(SaleStatus::OnSale))
        .await
        .map_err(error)?;
    Ok(http::ok(Value::Null))
}
