use crate::{
    error::Error,
    order::{Line, OrderChange, OrderResult, validate_lines},
    ports::{MemberLookup, NoticeKind, Notifications, OrderKeys, ProductCache, Store},
    product::{Product, ProductChange},
};
use std::sync::Arc;

pub struct Commerce {
    pub store: Arc<dyn Store>,
    pub products: Arc<dyn ProductCache>,
    pub keys: Arc<dyn OrderKeys>,
    pub members: Arc<dyn MemberLookup>,
    pub notifications: Arc<dyn Notifications>,
}

impl Commerce {
    pub async fn product(&self, id: i64) -> Result<Product, Error> {
        if let Some(product) = self.products.get(id).await {
            return Ok(product);
        }
        let product = self.store.product(id).await?;
        self.products.put(&product).await;
        Ok(product)
    }

    pub async fn change_product(&self, id: i64, change: ProductChange) -> Result<(), Error> {
        if self.store.change_product(id, change).await? {
            self.products.invalidate(id).await;
        }
        Ok(())
    }

    pub async fn place(
        &self,
        member: i64,
        key: &str,
        owner: &str,
        lines: Vec<Line>,
        traceparent: String,
    ) -> Result<i64, Error> {
        validate_lines(&lines)?;
        self.keys.reserve(member, key, owner).await?;
        if let Err(error) = self.members.lookup(member, &traceparent).await {
            self.keys.release(member, key, owner).await;
            return Err(error);
        }
        let result = match self.store.place(member, lines).await {
            Ok(result) => result,
            Err(error) => {
                if error != Error::CommitUnknown {
                    self.keys.release(member, key, owner).await;
                }
                return Err(error);
            }
        };
        self.after_change(&result, Some(NoticeKind::Placed), traceparent)
            .await;
        Ok(result.id)
    }

    pub async fn change_order(
        &self,
        id: i64,
        member: Option<i64>,
        operation: OrderChange,
        traceparent: String,
    ) -> Result<(), Error> {
        let result = self.store.change_order(id, member, operation).await?;
        let notice = match operation {
            OrderChange::Cancel => Some(NoticeKind::Canceled),
            OrderChange::Ship => Some(NoticeKind::Shipped),
            OrderChange::Deliver => None,
        };
        self.after_change(&result, notice, traceparent).await;
        Ok(())
    }

    async fn after_change(
        &self,
        result: &OrderResult,
        notice: Option<NoticeKind>,
        traceparent: String,
    ) {
        for product in &result.products {
            self.products.invalidate(*product).await;
        }
        if let Some(kind) = notice {
            self.notifications
                .enqueue(kind, result.id, result.member_id, traceparent)
                .await;
        }
    }
}
