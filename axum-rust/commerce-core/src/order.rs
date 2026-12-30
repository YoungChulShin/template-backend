use crate::{
    amount::Amount,
    error::Error,
    product::{Product, SaleStatus},
};
use chrono::NaiveDateTime;
use std::collections::BTreeMap;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum OrderStatus {
    Ordered,
    Shipping,
    Delivered,
    Canceled,
}

impl OrderStatus {
    pub fn parse(value: &str) -> Option<Self> {
        match value {
            "ORDERED" => Some(Self::Ordered),
            "SHIPPING" => Some(Self::Shipping),
            "DELIVERED" => Some(Self::Delivered),
            "CANCELED" => Some(Self::Canceled),
            _ => None,
        }
    }

    pub fn as_str(self) -> &'static str {
        match self {
            Self::Ordered => "ORDERED",
            Self::Shipping => "SHIPPING",
            Self::Delivered => "DELIVERED",
            Self::Canceled => "CANCELED",
        }
    }
}

#[derive(Clone, Copy, Debug)]
pub struct Line {
    pub product_id: i64,
    pub quantity: i32,
}

pub fn validate_lines(lines: &[Line]) -> Result<(), Error> {
    if lines.is_empty()
        || lines.len() > 100
        || lines
            .iter()
            .any(|line| line.product_id < 1 || line.quantity < 1)
    {
        return Err(Error::Invalid);
    }
    Ok(())
}

#[derive(Clone, Debug)]
pub struct OrderItem {
    pub product_id: i64,
    pub product_name: String,
    pub price: Amount,
    pub quantity: i32,
}

pub fn take_stock(
    products: &mut BTreeMap<i64, Product>,
    lines: &[Line],
) -> Result<Vec<OrderItem>, Error> {
    lines
        .iter()
        .map(|line| {
            let product = products
                .get_mut(&line.product_id)
                .ok_or(Error::ProductMissing)?;
            if product.status != SaleStatus::OnSale {
                return Err(Error::ProductStopped);
            }
            if product.stock < line.quantity {
                return Err(Error::Stock);
            }
            product.stock -= line.quantity;
            Ok(OrderItem {
                product_id: product.id,
                product_name: product.name.clone(),
                price: product.price,
                quantity: line.quantity,
            })
        })
        .collect()
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum OrderChange {
    Cancel,
    Ship,
    Deliver,
}

impl OrderChange {
    pub fn next(self, status: OrderStatus) -> Result<OrderStatus, Error> {
        match (self, status) {
            (Self::Cancel, OrderStatus::Ordered) => Ok(OrderStatus::Canceled),
            (Self::Ship, OrderStatus::Ordered) => Ok(OrderStatus::Shipping),
            (Self::Deliver, OrderStatus::Shipping) => Ok(OrderStatus::Delivered),
            _ => Err(Error::OrderStatus),
        }
    }
}

#[derive(Debug)]
pub struct Order {
    pub id: i64,
    pub member_id: i64,
    pub status: OrderStatus,
    pub ordered_at: NaiveDateTime,
    pub total: Amount,
    pub items: Vec<OrderItem>,
}

#[derive(Clone, Copy, Debug)]
pub struct OrderPage {
    pub member_id: Option<i64>,
    pub after: Option<i64>,
    pub page: u32,
    pub size: u32,
    pub status: Option<OrderStatus>,
}

pub struct OrderResult {
    pub id: i64,
    pub member_id: i64,
    pub products: Vec<i64>,
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn repeated_products_follow_request_order() {
        let mut products = BTreeMap::from([(
            1,
            Product {
                id: 1,
                name: "컵".into(),
                price: Amount::price("1").unwrap(),
                stock: 3,
                status: SaleStatus::OnSale,
            },
        )]);
        let lines = [
            Line {
                product_id: 1,
                quantity: 2,
            },
            Line {
                product_id: 1,
                quantity: 2,
            },
            Line {
                product_id: 2,
                quantity: 1,
            },
        ];
        assert_eq!(take_stock(&mut products, &lines).unwrap_err(), Error::Stock);
        assert_eq!(products[&1].stock, 1);
    }
}
