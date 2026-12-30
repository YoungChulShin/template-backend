use reqwest::Client;
use sqlx::{MySqlPool, mysql::MySqlPoolOptions};
use std::{
    net::TcpListener,
    process::{Child, Command, Stdio},
    time::Duration,
};
use testcontainers::{
    ContainerAsync, GenericImage, ImageExt,
    core::{IntoContainerPort, Mount},
    runners::AsyncRunner,
};
use tokio::time::{sleep, timeout};

pub fn free_port() -> u16 {
    TcpListener::bind("127.0.0.1:0")
        .unwrap()
        .local_addr()
        .unwrap()
        .port()
}

pub async fn mysql(database: &str) -> (ContainerAsync<GenericImage>, String, MySqlPool) {
    let container = GenericImage::new("mysql", "8.4")
        .with_exposed_port(3306.tcp())
        .with_mapped_port(free_port(), 3306.tcp())
        .with_mount(Mount::tmpfs_mount("/var/lib/mysql").with_size_bytes(1024 * 1024 * 1024))
        .with_env_var("MYSQL_ROOT_PASSWORD", "root-local")
        .with_env_var("MYSQL_DATABASE", database)
        .with_env_var("MYSQL_USER", "application")
        .with_env_var("MYSQL_PASSWORD", "test-local")
        .start()
        .await
        .expect("테스트 MySQL 시작");
    let host = container.get_host().await.unwrap();
    let port = container.get_host_port_ipv4(3306).await.unwrap();
    let address = format!("mysql://application:test-local@{host}:{port}/{database}");
    let pool = timeout(Duration::from_secs(60), async {
        loop {
            if let Ok(pool) = MySqlPoolOptions::new()
                .acquire_timeout(Duration::from_millis(300))
                .connect(&address)
                .await
            {
                return pool;
            }
            sleep(Duration::from_millis(150)).await;
        }
    })
    .await
    .expect("MySQL 연결 확인");
    (container, address, pool)
}

pub struct Server {
    pub url: String,
    pub addr: std::net::SocketAddr,
    pub child: Child,
}

impl Server {
    pub async fn start(executable: &str, database: &str, settings: &[(&str, &str)]) -> Self {
        let socket = TcpListener::bind("127.0.0.1:0").unwrap();
        let addr = socket.local_addr().unwrap();
        drop(socket);
        let child = Command::new(executable)
            .env("HTTP_ADDR", addr.to_string())
            .env("DB_WRITER_URL", database)
            .env("DB_READER_URL", "")
            .env("DB_RUN_MIGRATIONS", "true")
            .envs(settings.iter().copied())
            .stdout(Stdio::piped())
            .spawn()
            .unwrap();
        let mut server = Self {
            url: format!("http://{addr}"),
            addr,
            child,
        };
        let client = Client::new();
        timeout(Duration::from_secs(15), async {
            loop {
                if let Some(status) = server.child.try_wait().unwrap() {
                    panic!("서비스가 종료되었습니다. {status}");
                }
                if client
                    .get(format!("{}/actuator/health/readiness", server.url))
                    .send()
                    .await
                    .is_ok_and(|response| response.status().is_success())
                {
                    return;
                }
                sleep(Duration::from_millis(25)).await;
            }
        })
        .await
        .expect("서비스가 준비되었습니다");
        server
    }
}

impl Drop for Server {
    fn drop(&mut self) {
        let _ = self.child.kill();
        let _ = self.child.wait();
    }
}
