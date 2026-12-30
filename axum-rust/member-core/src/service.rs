use crate::member::{Error, Member, RegisterMember, normalize_phone};
use async_trait::async_trait;

#[async_trait]
pub trait MemberStore: Send + Sync {
    async fn insert(&self, member: RegisterMember) -> Result<i64, Error>;
    async fn by_phone(&self, phone: String) -> Result<Option<Member>, Error>;
    async fn by_id(&self, id: i64) -> Result<Option<Member>, Error>;
}

pub struct Members<T>(pub T);

impl<T: MemberStore> Members<T> {
    pub async fn register(&self, name: String, phone: &str, gender: &str) -> Result<i64, Error> {
        self.0
            .insert(RegisterMember::new(name, phone, gender)?)
            .await
    }

    pub async fn login(&self, phone: &str) -> Result<Member, Error> {
        self.0
            .by_phone(normalize_phone(phone)?)
            .await?
            .ok_or(Error::Missing)
    }

    pub async fn get(&self, id: i64) -> Result<Member, Error> {
        self.0.by_id(id).await?.ok_or(Error::Missing)
    }
}
