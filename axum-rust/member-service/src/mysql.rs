use async_trait::async_trait;
use chrono::{NaiveDateTime, Utc};
use common::db::{Database, Error as DbError};
use member_core::{Error, Gender, Member, MemberStore, RegisterMember};
use sqlx::{Connection, FromRow};

#[derive(Clone)]
pub struct MySqlMembers(pub Database);

#[derive(FromRow)]
struct Row {
    id: i64,
    name: String,
    phone_number: String,
    gender: String,
    registered_at: NaiveDateTime,
}

impl Row {
    fn domain(self) -> Result<Member, Error> {
        Ok(Member {
            id: self.id,
            name: self.name,
            phone_number: self.phone_number,
            gender: Gender::parse(&self.gender).ok_or(Error::Internal)?,
            registered_at: self.registered_at,
        })
    }
}

fn map(error: DbError) -> Error {
    if error.unavailable() {
        return Error::Unavailable;
    }
    if let DbError::Sql(sqlx::Error::Database(error)) = &error
        && error.is_unique_violation()
    {
        return Error::DuplicatePhone;
    }
    tracing::error!("회원 DB 처리에 실패했습니다");
    Error::Internal
}

#[async_trait]
impl MemberStore for MySqlMembers {
    async fn insert(&self, member: RegisterMember) -> Result<i64, Error> {
        self.0.write(move |conn| Box::pin(async move {
            let mut trx = conn.begin().await?;
            let now = Utc::now().naive_utc();
            let result = sqlx::query("INSERT INTO members (name, phone_number, gender, registered_at, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?)")
                .bind(member.name).bind(member.phone_number).bind(member.gender.as_str())
                .bind(now).bind(now).bind(now).execute(&mut *trx).await?;
            trx.commit().await.map_err(|_| DbError::CommitUnknown)?;
            i64::try_from(result.last_insert_id()).map_err(|_| DbError::Sql(sqlx::Error::ColumnNotFound("id".into())))
        })).await.map_err(map)
    }

    async fn by_phone(&self, phone: String) -> Result<Option<Member>, Error> {
        self.0.read(move |conn| Box::pin(async move {
            Ok(sqlx::query_as::<_, Row>("SELECT id, name, phone_number, CONVERT(gender USING utf8mb4) COLLATE utf8mb4_general_ci AS gender, registered_at FROM members WHERE phone_number = ?")
                .bind(phone).fetch_optional(conn).await?)
        })).await.map_err(map)?.map(Row::domain).transpose()
    }

    async fn by_id(&self, id: i64) -> Result<Option<Member>, Error> {
        self.0.read(move |conn| Box::pin(async move {
            Ok(sqlx::query_as::<_, Row>("SELECT id, name, phone_number, CONVERT(gender USING utf8mb4) COLLATE utf8mb4_general_ci AS gender, registered_at FROM members WHERE id = ?")
                .bind(id).fetch_optional(conn).await?)
        })).await.map_err(map)?.map(Row::domain).transpose()
    }
}
