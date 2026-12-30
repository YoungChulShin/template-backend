use super::{App, Params, Query, Reply, amount, error, path_id};
use axum::{
    Extension,
    extract::{RawQuery, State},
    http::HeaderMap,
};
use commerce_core::{Line, Order, OrderChange, OrderPage, OrderStatus};
use common::http::{self, Error, Trace};
use serde::Deserialize;
use serde_json::{Value, json};
use uuid::Uuid;

fn order_json(order: &Order, owner: bool, details: bool) -> Value {
    let mut json = json!({
        "orderId": order.id, "status": order.status.as_str(), "totalAmount": amount(order.total), "orderedAt": http::timestamp(order.ordered_at),
    });
    if owner {
        json["memberId"] = json!(order.member_id);
    }
    if details {
        json["items"] = Value::Array(order.items.iter().map(|item| json!({
            "productId": item.product_id, "productName": item.product_name, "orderPrice": amount(item.price),
            "quantity": item.quantity, "itemAmount": amount(item.price.times(item.quantity)),
        })).collect());
    }
    json
}

fn order_status(query: &Query) -> Result<Option<OrderStatus>, Error> {
    query
        .get("status")
        .map(|s| OrderStatus::parse(s).ok_or(Error::Invalid))
        .transpose()
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct OrderLine {
    product_id: i64,
    quantity: i32,
}
#[derive(Deserialize)]
struct Placement {
    items: Vec<OrderLine>,
}

pub(super) async fn place(
    State(app): App,
    headers: HeaderMap,
    Extension(trace): Extension<Trace>,
    Extension(value): Extension<Value>,
) -> Reply {
    let member = http::user_id(&headers)?;
    let key = headers
        .get("idempotency-key")
        .and_then(|value| value.to_str().ok())
        .filter(|key| {
            (1..=64).contains(&key.len())
                && key
                    .bytes()
                    .all(|b| b.is_ascii_alphanumeric() || matches!(b, b'-' | b'_'))
        })
        .ok_or(Error::Invalid)?;
    let request: Placement = http::parse(value)?;
    let lines = request
        .items
        .into_iter()
        .map(|line| Line {
            product_id: line.product_id,
            quantity: line.quantity,
        })
        .collect();
    let owner = Uuid::new_v4().simple().to_string();
    let id = app
        .place(member, key, &owner, lines, trace.outbound())
        .await
        .map_err(error)?;
    Ok(http::created(json!({"orderId": id})))
}

pub(super) async fn order(State(app): App, params: Params, headers: HeaderMap) -> Reply {
    let order = app
        .store
        .order(path_id(params)?, Some(http::user_id(&headers)?))
        .await
        .map_err(error)?;
    Ok(http::ok(order_json(&order, true, true)))
}
pub(super) async fn admin_order(State(app): App, params: Params) -> Reply {
    let order = app
        .store
        .order(path_id(params)?, None)
        .await
        .map_err(error)?;
    Ok(http::ok(order_json(&order, true, true)))
}
pub(super) async fn orders(State(app): App, RawQuery(raw): RawQuery, headers: HeaderMap) -> Reply {
    let member_id = Some(http::user_id(&headers)?);
    let query = Query::new(raw);
    let status = order_status(&query)?;
    let page = query.integer("page", 0, 0, 21_474_836)?;
    let size = query.size()?;
    let (orders, total) = app
        .store
        .orders(OrderPage {
            member_id,
            after: None,
            page,
            size,
            status,
        })
        .await
        .map_err(error)?;
    let total_pages = total.div_ceil(u64::from(size));
    let content: Vec<_> = orders
        .iter()
        .map(|order| order_json(order, false, false))
        .collect();
    Ok(http::ok(
        json!({"content": content, "currentPage": page, "totalPages": total_pages, "totalElements": total,
        "size": size, "hasNext": u64::from(page) + 1 < total_pages, "hasPrevious": page > 0}),
    ))
}
pub(super) async fn admin_orders(State(app): App, RawQuery(raw): RawQuery) -> Reply {
    let query = Query::new(raw);
    let status = order_status(&query)?;
    let size = query.size()?;
    let after = query.get("lastOrderId").map(http::id).transpose()?;
    let (mut orders, _) = app
        .store
        .orders(OrderPage {
            member_id: None,
            after,
            page: 0,
            size,
            status,
        })
        .await
        .map_err(error)?;
    let has_next = orders.len() > size as usize;
    orders.truncate(size as usize);
    let content: Vec<_> = orders
        .iter()
        .map(|order| order_json(order, true, false))
        .collect();
    Ok(http::ok(json!({"content":content, "hasNext":has_next})))
}
pub(super) async fn cancel(
    State(app): App,
    params: Params,
    headers: HeaderMap,
    Extension(trace): Extension<Trace>,
) -> Reply {
    let id = path_id(params)?;
    app.change_order(
        id,
        Some(http::user_id(&headers)?),
        OrderChange::Cancel,
        trace.outbound(),
    )
    .await
    .map_err(error)?;
    Ok(http::ok(Value::Null))
}
pub(super) async fn ship(
    State(app): App,
    params: Params,
    Extension(trace): Extension<Trace>,
) -> Reply {
    app.change_order(path_id(params)?, None, OrderChange::Ship, trace.outbound())
        .await
        .map_err(error)?;
    Ok(http::ok(Value::Null))
}
pub(super) async fn deliver(
    State(app): App,
    params: Params,
    Extension(trace): Extension<Trace>,
) -> Reply {
    app.change_order(
        path_id(params)?,
        None,
        OrderChange::Deliver,
        trace.outbound(),
    )
    .await
    .map_err(error)?;
    Ok(http::ok(Value::Null))
}
