use crate::{
    amount::Amount,
    error::Error,
    order::{Line, Order, OrderChange, OrderPage, OrderResult},
    product::{Product, ProductChange, ProductPage},
};
use async_trait::async_trait;

#[async_trait]
pub trait Store: Send + Sync {
    async fn create_product(&self, name: String, price: Amount, stock: i32) -> Result<i64, Error>;
    async fn product(&self, id: i64) -> Result<Product, Error>;
    async fn products(&self, query: ProductPage) -> Result<Vec<Product>, Error>;
    async fn change_product(&self, id: i64, change: ProductChange) -> Result<bool, Error>;
    async fn place(&self, member: i64, lines: Vec<Line>) -> Result<OrderResult, Error>;
    async fn order(&self, id: i64, member: Option<i64>) -> Result<Order, Error>;
    async fn orders(&self, query: OrderPage) -> Result<(Vec<Order>, u64), Error>;
    async fn change_order(
        &self,
        id: i64,
        member: Option<i64>,
        operation: OrderChange,
    ) -> Result<OrderResult, Error>;
}

#[async_trait]
pub trait ProductCache: Send + Sync {
    async fn get(&self, product: i64) -> Option<Product>;
    async fn put(&self, product: &Product);
    async fn invalidate(&self, product: i64);
}

#[async_trait]
pub trait OrderKeys: Send + Sync {
    async fn reserve(&self, member: i64, key: &str, owner: &str) -> Result<(), Error>;
    async fn release(&self, member: i64, key: &str, owner: &str);
}

#[derive(Clone, Debug)]
pub struct MemberContact {
    pub phone_number: String,
}

#[async_trait]
pub trait MemberLookup: Send + Sync {
    async fn lookup(&self, member: i64, traceparent: &str) -> Result<MemberContact, Error>;
}

#[derive(Clone, Copy, Debug)]
pub enum NoticeKind {
    Placed,
    Canceled,
    Shipped,
}

#[async_trait]
pub trait Notifications: Send + Sync {
    async fn enqueue(&self, kind: NoticeKind, order: i64, member: i64, traceparent: String);
}
