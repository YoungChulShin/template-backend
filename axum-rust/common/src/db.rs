use crate::{flag, limit, milliseconds, setting};
use anyhow::{Context, Result};
use sqlx::{
    Connection, MySqlConnection, MySqlPool,
    migrate::Migrator,
    mysql::{MySqlConnectOptions, MySqlPoolOptions},
};
use std::{future::Future, pin::Pin, time::Duration};
use tokio::time::timeout;

pub type Operation<'a, T> = Pin<Box<dyn Future<Output = Result<T, Error>> + Send + 'a>>;

#[derive(Debug)]
pub enum Error {
    Sql(sqlx::Error),
    Unavailable,
    CommitUnknown,
}

impl From<sqlx::Error> for Error {
    fn from(error: sqlx::Error) -> Self {
        Self::Sql(error)
    }
}

impl Error {
    pub fn unavailable(&self) -> bool {
        match self {
            Self::Unavailable | Self::CommitUnknown => true,
            Self::Sql(error) => match error {
                sqlx::Error::PoolTimedOut
                | sqlx::Error::PoolClosed
                | sqlx::Error::Io(_)
                | sqlx::Error::Protocol(_) => true,
                sqlx::Error::Database(error) => error
                    .try_downcast_ref::<sqlx::mysql::MySqlDatabaseError>()
                    .is_some_and(|error| {
                        matches!(
                            error.number(),
                            1040 | 1053 | 1205 | 1213 | 1317 | 2006 | 2013 | 3024
                        )
                    }),
                _ => false,
            },
        }
    }
}

#[derive(Clone)]
pub struct Database {
    writer: MySqlPool,
    reader: MySqlPool,
    writer_options: MySqlConnectOptions,
    reader_options: MySqlConnectOptions,
    query_time: Duration,
    transaction_time: Duration,
    connect_time: Duration,
    disconnect_time: Duration,
}

impl Database {
    pub async fn open(service: &str, migrations: &'static Migrator) -> Result<Self> {
        let writer_url = setting(
            "DB_WRITER_URL",
            &format!("mysql://{service}:{service}-local@127.0.0.1:13306/{service}"),
        )?;
        let reader_url = setting("DB_READER_URL", "")?;
        let writer_options = writer_url
            .parse::<MySqlConnectOptions>()
            .map_err(|_| anyhow::anyhow!("writer DB 주소가 잘못되었습니다"))?;
        let reader_options = if reader_url.is_empty() {
            writer_options.clone()
        } else {
            reader_url
                .parse()
                .map_err(|_| anyhow::anyhow!("reader DB 주소가 잘못되었습니다"))?
        };
        let acquire_time = milliseconds("DB_ACQUIRE_MS", 3000)?;
        let connect_time = milliseconds("DB_CONNECT_MS", 3000)?;
        let query_time = milliseconds("DB_QUERY_MS", 3000)?;
        let transaction_time = milliseconds("DB_TRANSACTION_MS", 5000)?;
        let disconnect_time = milliseconds("DB_DISCONNECT_MS", 10000)?;
        let writer_size = limit("DB_WRITER_MAX", 10)? as u32;
        let reader_size = limit("DB_READER_MAX", 10)? as u32;
        let migrate = flag("DB_RUN_MIGRATIONS", false)?;
        let writer = timeout(
            connect_time,
            pool(writer_size, acquire_time, false).connect_with(writer_options.clone()),
        )
        .await
        .context("writer DB 연결 시간 초과")??;
        if migrate {
            migrations
                .run(&writer)
                .await
                .context("DB 마이그레이션 실패")?;
        }
        let reader = timeout(
            connect_time,
            pool(reader_size, acquire_time, true).connect_with(reader_options.clone()),
        )
        .await
        .context("reader DB 연결 시간 초과")??;
        Ok(Self {
            writer,
            reader,
            writer_options,
            reader_options,
            query_time,
            transaction_time,
            connect_time,
            disconnect_time,
        })
    }

    pub async fn read<T>(
        &self,
        operation: impl for<'a> FnOnce(&'a mut MySqlConnection) -> Operation<'a, T>,
    ) -> Result<T, Error> {
        self.run(
            &self.reader,
            &self.reader_options,
            self.query_time,
            operation,
        )
        .await
    }

    pub async fn write<T>(
        &self,
        operation: impl for<'a> FnOnce(&'a mut MySqlConnection) -> Operation<'a, T>,
    ) -> Result<T, Error> {
        self.run(
            &self.writer,
            &self.writer_options,
            self.transaction_time,
            operation,
        )
        .await
    }

    async fn run<T>(
        &self,
        pool: &MySqlPool,
        options: &MySqlConnectOptions,
        duration: Duration,
        operation: impl for<'a> FnOnce(&'a mut MySqlConnection) -> Operation<'a, T>,
    ) -> Result<T, Error> {
        let mut connection = pool.acquire().await?;
        let id = timeout(
            self.query_time,
            sqlx::query_scalar::<_, u64>("SELECT CAST(CONNECTION_ID() AS UNSIGNED)")
                .fetch_one(&mut *connection),
        )
        .await;
        let id = match id {
            Ok(Ok(id)) => id,
            Ok(Err(error)) => {
                connection.close_on_drop();
                return Err(error.into());
            }
            Err(_) => {
                connection.close_on_drop();
                return Err(Error::Unavailable);
            }
        };
        match timeout(duration, operation(&mut connection)).await {
            Ok(result) => result,
            Err(_) => {
                connection.close_on_drop();
                let kill = async {
                    let mut control =
                        timeout(self.connect_time, MySqlConnection::connect_with(options))
                            .await
                            .ok()?
                            .ok()?;
                    sqlx::query(&format!("KILL CONNECTION {id}"))
                        .execute(&mut control)
                        .await
                        .ok()?;
                    Some(())
                };
                if !matches!(timeout(self.disconnect_time, kill).await, Ok(Some(()))) {
                    tracing::warn!("시간이 지난 DB 연결을 닫습니다");
                }
                Err(Error::Unavailable)
            }
        }
    }

    pub async fn healthy(&self) -> bool {
        let (writer, reader) = tokio::join!(self.writer.acquire(), self.reader.acquire());
        writer.is_ok() && reader.is_ok()
    }

    pub async fn close(&self) {
        tokio::join!(self.writer.close(), self.reader.close());
    }
}

fn pool(max: u32, wait: Duration, read_only: bool) -> MySqlPoolOptions {
    MySqlPoolOptions::new()
        .max_connections(max)
        .acquire_timeout(wait)
        .after_connect(move |connection, _| {
            Box::pin(async move {
                if read_only {
                    sqlx::query("SET SESSION TRANSACTION READ ONLY")
                        .execute(connection)
                        .await?;
                }
                Ok(())
            })
        })
}
