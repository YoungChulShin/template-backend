use async_trait::async_trait;
use chrono::{NaiveDateTime, Utc};
use commerce_core::{
    self as domain, Amount, Error, Line, Order, OrderChange, OrderItem, OrderPage, OrderResult,
    OrderStatus, Product, ProductChange, ProductPage, SaleStatus, Store,
};
use common::db::{Database, Error as DbError};
use sqlx::{Connection, FromRow, MySql, MySqlConnection, QueryBuilder, Transaction};
use std::{
    collections::{BTreeMap, BTreeSet},
    future::Future,
    pin::Pin,
    sync::{
        Arc,
        atomic::{AtomicBool, Ordering},
    },
};

#[derive(Clone)]
pub struct MySqlShop(pub Database);

type Business<T> = Result<Result<T, Error>, DbError>;
type TxWork<'a, T> = Pin<Box<dyn Future<Output = Business<T>> + Send + 'a>>;

const PRODUCT_COLUMNS: &str = "id, name, CAST(price AS CHAR) AS price, stock_quantity, CONVERT(sale_status USING utf8mb4) COLLATE utf8mb4_general_ci AS sale_status";
const ORDER_COLUMNS: &str = "id, member_id, CONVERT(status USING utf8mb4) COLLATE utf8mb4_general_ci AS status, ordered_at, version";

#[derive(FromRow)]
struct ProductRow {
    id: i64,
    name: String,
    price: String,
    stock_quantity: i32,
    sale_status: String,
}

impl ProductRow {
    fn domain(self) -> Result<Product, Error> {
        Ok(Product {
            id: self.id,
            name: self.name,
            price: Amount::database(&self.price)?,
            stock: self.stock_quantity,
            status: SaleStatus::parse(&self.sale_status).ok_or(Error::Internal)?,
        })
    }
}

#[derive(FromRow)]
struct OrderRow {
    id: i64,
    member_id: i64,
    status: String,
    ordered_at: NaiveDateTime,
    version: i64,
}

impl OrderRow {
    fn status(&self) -> Result<OrderStatus, Error> {
        OrderStatus::parse(&self.status).ok_or(Error::Internal)
    }

    fn domain(self, total: Amount, items: Vec<OrderItem>) -> Result<Order, Error> {
        Ok(Order {
            id: self.id,
            member_id: self.member_id,
            status: self.status()?,
            ordered_at: self.ordered_at,
            total,
            items,
        })
    }
}

#[derive(FromRow)]
struct ItemRow {
    product_id: i64,
    product_name: String,
    price: String,
    quantity: i32,
}

impl ItemRow {
    fn domain(self) -> Result<OrderItem, Error> {
        Ok(OrderItem {
            product_id: self.product_id,
            product_name: self.product_name,
            price: Amount::database(&self.price)?,
            quantity: self.quantity,
        })
    }
}

fn db_error(error: DbError) -> Error {
    if matches!(error, DbError::CommitUnknown) {
        return Error::CommitUnknown;
    }
    if error.unavailable() {
        return Error::Unavailable;
    }
    tracing::error!("상품·주문 DB 처리에 실패했습니다");
    Error::Internal
}

impl MySqlShop {
    async fn transaction<T: Send>(
        &self,
        work: impl for<'a> FnOnce(&'a mut MySqlConnection) -> TxWork<'a, T> + Send + 'static,
    ) -> Result<T, Error> {
        let committing = Arc::new(AtomicBool::new(false));
        let dispatched = committing.clone();
        let result = self
            .0
            .write(move |conn| {
                Box::pin(async move {
                    let mut transaction = conn.begin().await?;
                    let result = work(&mut transaction).await;
                    match result {
                        Ok(Ok(data)) => {
                            dispatched.store(true, Ordering::Release);
                            transaction
                                .commit()
                                .await
                                .map_err(|_| DbError::CommitUnknown)?;
                            Ok(Ok(data))
                        }
                        other => {
                            transaction.rollback().await?;
                            other
                        }
                    }
                })
            })
            .await;
        match result {
            Err(_) if committing.load(Ordering::Acquire) => Err(Error::CommitUnknown),
            Err(error) => Err(db_error(error)),
            Ok(result) => result,
        }
    }
}

#[async_trait]
impl Store for MySqlShop {
    async fn create_product(&self, name: String, price: Amount, stock: i32) -> Result<i64, Error> {
        self.transaction(move |conn| Box::pin(async move {
            let now = Utc::now().naive_utc();
            let result = sqlx::query("INSERT INTO products (name, price, stock_quantity, sale_status, created_at, updated_at) VALUES (?, ?, ?, 'ON_SALE', ?, ?)")
                .bind(name).bind(price.to_string()).bind(stock).bind(now).bind(now).execute(conn).await?;
            Ok(i64::try_from(result.last_insert_id()).map_err(|_| Error::Internal))
        })).await
    }

    async fn product(&self, id: i64) -> Result<Product, Error> {
        let row = self
            .0
            .read(move |conn| Box::pin(async move { Ok(find_product(conn, id, false).await?) }))
            .await
            .map_err(db_error)?;
        row.ok_or(Error::ProductMissing)?.domain()
    }

    async fn products(&self, query: ProductPage) -> Result<Vec<Product>, Error> {
        self.0
            .read(move |conn| {
                Box::pin(async move {
                    let mut builder = QueryBuilder::<MySql>::new(format!(
                        "SELECT {PRODUCT_COLUMNS} FROM products WHERE entity_status = 'ACTIVE'"
                    ));
                    if let Some(after) = query.after {
                        builder.push(" AND id > ").push_bind(after);
                    }
                    if let Some(status) = query.status {
                        builder
                            .push(" AND sale_status = ")
                            .push_bind(status.as_str());
                    }
                    builder
                        .push(" ORDER BY id LIMIT ")
                        .push_bind(query.size + 1);
                    Ok(builder
                        .build_query_as::<ProductRow>()
                        .fetch_all(conn)
                        .await?)
                })
            })
            .await
            .map_err(db_error)?
            .into_iter()
            .map(ProductRow::domain)
            .collect()
    }

    async fn change_product(&self, id: i64, change: ProductChange) -> Result<bool, Error> {
        self.transaction(move |conn| Box::pin(async move {
            let Some(row) = find_product(conn, id, true).await? else { return Ok(Err(Error::ProductMissing)); };
            let now = Utc::now().naive_utc();
            match change {
                ProductChange::Info { name, price } => {
                    if row.name == name && Amount::database(&row.price) == Ok(price) { return Ok(Ok(false)); }
                    sqlx::query("UPDATE products SET name = ?, price = ?, updated_at = ? WHERE id = ?")
                        .bind(name).bind(price.to_string()).bind(now).bind(id).execute(conn).await?;
                }
                ProductChange::Sale(status) => {
                    if row.sale_status == status.as_str() { return Ok(Ok(false)); }
                    sqlx::query("UPDATE products SET sale_status = ?, updated_at = ? WHERE id = ?")
                        .bind(status.as_str()).bind(now).bind(id).execute(conn).await?;
                }
                ProductChange::Delete => {
                    sqlx::query("UPDATE products SET entity_status = 'DELETED', updated_at = ? WHERE id = ?")
                        .bind(now).bind(id).execute(conn).await?;
                }
            }
            Ok(Ok(true))
        })).await
    }

    async fn place(&self, member: i64, lines: Vec<Line>) -> Result<OrderResult, Error> {
        self.transaction(move |conn| Box::pin(async move {
            let products: BTreeSet<_> = lines.iter().map(|line| line.product_id).collect();
            let mut locked = BTreeMap::new();
            for id in products {
                if let Some(row) = find_product(conn, id, true).await? {
                    match row.domain() {
                        Ok(product) => { locked.insert(id, product); }
                        Err(error) => return Ok(Err(error)),
                    }
                }
            }
            let items = match domain::take_stock(&mut locked, &lines) {
                Ok(items) => items,
                Err(error) => return Ok(Err(error)),
            };
            let now = Utc::now().naive_utc();
            let result = sqlx::query("INSERT INTO orders (member_id, status, ordered_at, created_at, updated_at) VALUES (?, 'ORDERED', ?, ?, ?)")
                .bind(member).bind(now).bind(now).bind(now).execute(&mut *conn).await?;
            let Ok(id) = i64::try_from(result.last_insert_id()) else { return Ok(Err(Error::Internal)); };
            let mut query = QueryBuilder::<MySql>::new("INSERT INTO order_items (order_id, product_id, order_price, quantity, product_name) ");
            query.push_values(items, |mut row, item| {
                row.push_bind(id).push_bind(item.product_id).push_bind(item.price.to_string()).push_bind(item.quantity).push_bind(item.product_name);
            });
            query.build().execute(&mut *conn).await?;
            for product in locked.values() {
                sqlx::query("UPDATE products SET stock_quantity = ?, updated_at = ? WHERE id = ?")
                    .bind(product.stock).bind(now).bind(product.id).execute(&mut *conn).await?;
            }
            Ok(Ok(OrderResult { id, member_id: member, products: locked.into_keys().collect() }))
        })).await
    }

    async fn order(&self, id: i64, member: Option<i64>) -> Result<Order, Error> {
        self.0
            .read(move |conn| {
                Box::pin(async move {
                    let Some(row) = find_order(conn, id, member).await? else {
                        return Ok(Err(Error::OrderMissing));
                    };
                    let rows = order_items(conn, id).await?;
                    let items: Result<Vec<_>, _> = rows.into_iter().map(ItemRow::domain).collect();
                    Ok(items.and_then(|items| {
                        let total = items
                            .iter()
                            .map(|item| item.price.times(item.quantity))
                            .sum();
                        row.domain(total, items)
                    }))
                })
            })
            .await
            .map_err(db_error)?
    }

    async fn orders(&self, query: OrderPage) -> Result<(Vec<Order>, u64), Error> {
        self.0.read(move |conn| Box::pin(async move {
            let mut txn: Transaction<'_, MySql> = conn.begin().await?;
            let mut orders = QueryBuilder::<MySql>::new(format!("SELECT {ORDER_COLUMNS} FROM orders WHERE 1 = 1"));
            filters(&mut orders, query);
            if let Some(after) = query.after { orders.push(" AND id < ").push_bind(after); }
            orders.push(" ORDER BY id DESC LIMIT ").push_bind(if query.member_id.is_some() { query.size } else { query.size + 1 });
            if query.member_id.is_some() { orders.push(" OFFSET ").push_bind(u64::from(query.page) * u64::from(query.size)); }
            let rows = orders.build_query_as::<OrderRow>().fetch_all(&mut *txn).await?;
            let mut totals = BTreeMap::new();
            if !rows.is_empty() {
                let mut sums = QueryBuilder::<MySql>::new("SELECT order_id, CAST(SUM(order_price * quantity) AS CHAR) FROM order_items WHERE order_id IN (");
                let mut cols = sums.separated(", ");
                for row in &rows { cols.push_bind(row.id); }
                sums.push(") GROUP BY order_id");
                for (id, text) in sums.build_query_as::<(i64, String)>().fetch_all(&mut *txn).await? {
                    match Amount::database(&text) {
                        Ok(amount) => { totals.insert(id, amount); }
                        Err(error) => return Ok(Err(error)),
                    }
                }
            }
            let count = if query.member_id.is_some() {
                let mut count = QueryBuilder::<MySql>::new("SELECT CAST(COUNT(*) AS SIGNED) FROM orders WHERE 1 = 1");
                filters(&mut count, query);
                count.build_query_scalar::<i64>().fetch_one(&mut *txn).await? as u64
            } else { 0 };
            txn.commit().await?;
            Ok(rows.into_iter().map(|row| {
                let amount = totals.remove(&row.id).ok_or(Error::Internal)?;
                row.domain(amount, Vec::new())
            }).collect::<Result<Vec<_>, _>>().map(|orders| (orders, count)))
        })).await.map_err(db_error)?
    }

    async fn change_order(
        &self,
        id: i64,
        member: Option<i64>,
        operation: OrderChange,
    ) -> Result<OrderResult, Error> {
        self.transaction(move |conn| Box::pin(async move {
            let Some(row) = find_order(conn, id, member).await? else { return Ok(Err(Error::OrderMissing)); };
            let next = match row.status().and_then(|status| operation.next(status)) {
                Ok(status) => status,
                Err(error) => return Ok(Err(error)),
            };
            let now = Utc::now().naive_utc();
            let updated = sqlx::query("UPDATE orders SET status = ?, updated_at = ?, version = version + 1 WHERE id = ? AND version = ?")
                .bind(next.as_str()).bind(now).bind(id).bind(row.version).execute(&mut *conn).await?;
            if updated.rows_affected() == 0 { return Ok(Err(Error::OrderChanged)); }
            let mut restore = BTreeMap::<i64, i64>::new();
            if operation == OrderChange::Cancel {
                for item in order_items(conn, id).await? {
                    *restore.entry(item.product_id).or_default() += i64::from(item.quantity);
                }
                for (&product, &quantity) in &restore {
                    sqlx::query("UPDATE products SET stock_quantity = stock_quantity + ?, updated_at = ? WHERE id = ?")
                        .bind(quantity).bind(now).bind(product).execute(&mut *conn).await?;
                }
            }
            Ok(Ok(OrderResult { id, member_id: row.member_id, products: restore.into_keys().collect() }))
        })).await
    }
}

fn filters(builder: &mut QueryBuilder<'_, MySql>, query: OrderPage) {
    if let Some(member) = query.member_id {
        builder.push(" AND member_id = ").push_bind(member);
    }
    if let Some(status) = query.status {
        builder.push(" AND status = ").push_bind(status.as_str());
    }
}

async fn find_product(
    conn: &mut MySqlConnection,
    id: i64,
    lock: bool,
) -> Result<Option<ProductRow>, sqlx::Error> {
    let suffix = if lock { " FOR UPDATE" } else { "" };
    sqlx::query_as(&format!(
        "SELECT {PRODUCT_COLUMNS} FROM products WHERE id = ? AND entity_status = 'ACTIVE'{suffix}"
    ))
    .bind(id)
    .fetch_optional(conn)
    .await
}

async fn find_order(
    conn: &mut MySqlConnection,
    id: i64,
    member: Option<i64>,
) -> Result<Option<OrderRow>, sqlx::Error> {
    let mut query =
        QueryBuilder::<MySql>::new(format!("SELECT {ORDER_COLUMNS} FROM orders WHERE id = "));
    query.push_bind(id);
    if let Some(member) = member {
        query.push(" AND member_id = ").push_bind(member);
    }
    query.build_query_as().fetch_optional(conn).await
}

async fn order_items(conn: &mut MySqlConnection, id: i64) -> Result<Vec<ItemRow>, sqlx::Error> {
    sqlx::query_as("SELECT product_id, product_name, CAST(order_price AS CHAR) AS price, quantity FROM order_items WHERE order_id = ? ORDER BY id")
        .bind(id).fetch_all(conn).await
}
