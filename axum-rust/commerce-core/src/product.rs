use crate::{amount::Amount, error::Error};

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum SaleStatus {
    OnSale,
    Stopped,
}

impl SaleStatus {
    pub fn parse(value: &str) -> Option<Self> {
        match value {
            "ON_SALE" => Some(Self::OnSale),
            "STOPPED" => Some(Self::Stopped),
            _ => None,
        }
    }

    pub fn as_str(self) -> &'static str {
        match self {
            Self::OnSale => "ON_SALE",
            Self::Stopped => "STOPPED",
        }
    }
}

#[derive(Clone, Debug)]
pub struct Product {
    pub id: i64,
    pub name: String,
    pub price: Amount,
    pub stock: i32,
    pub status: SaleStatus,
}

pub fn product_name(name: &str) -> Result<(), Error> {
    if name.chars().count() > 255
        || !name.chars().any(|c| {
            !matches!(c,
        '\u{0009}'..='\u{000d}' | '\u{001c}'..='\u{0020}' | '\u{1680}' |
        '\u{2000}'..='\u{2006}' | '\u{2008}'..='\u{200a}' | '\u{2028}' |
        '\u{2029}' | '\u{205f}' | '\u{3000}')
        })
    {
        return Err(Error::Invalid);
    }
    Ok(())
}

#[derive(Clone, Debug)]
pub enum ProductChange {
    Info { name: String, price: Amount },
    Sale(SaleStatus),
    Delete,
}

#[derive(Clone, Copy, Debug)]
pub struct ProductPage {
    pub after: Option<i64>,
    pub status: Option<SaleStatus>,
    pub size: u32,
}
