use crate::{
    db::Database,
    settings::{milliseconds, setting},
};
use anyhow::{Context, Result};
use axum::Router;
use std::{net::SocketAddr, time::Duration};
use tokio::{
    net::TcpListener,
    signal::unix::{SignalKind, signal},
    sync::oneshot,
    time::timeout,
};
use tokio_util::task::TaskTracker;

pub async fn serve(
    router: Router,
    db: Database,
    requests: TaskTracker,
    notifications: TaskTracker,
) -> Result<()> {
    let address = setting("HTTP_ADDR", "0.0.0.0:8080")?
        .parse::<SocketAddr>()
        .context("HTTP 주소가 잘못되었습니다")?;
    let request_time = milliseconds("SHUTDOWN_REQUEST_MS", 30_000)?;
    let notification_time = milliseconds("SHUTDOWN_NOTIFICATION_MS", 10_000)?;
    let listener = TcpListener::bind(address)
        .await
        .context("HTTP 주소를 열 수 없습니다")?;
    let mut term = signal(SignalKind::terminate())?;
    let mut interrupt = signal(SignalKind::interrupt())?;
    let (stop, stopped) = oneshot::channel();
    let mut server = tokio::spawn(async move {
        axum::serve(listener, router)
            .with_graceful_shutdown(async {
                let _ = stopped.await;
            })
            .await
    });
    tokio::select! {
        _ = term.recv() => {},
        _ = interrupt.recv() => {},
        result = &mut server => { result??; return Ok(()); }
    }
    let _ = stop.send(());
    let _ = timeout(request_time, async {
        let _ = (&mut server).await;
        requests.close();
        requests.wait().await;
    })
    .await;
    server.abort();
    notifications.close();
    let _ = timeout(notification_time, notifications.wait()).await;
    let _ = timeout(Duration::from_secs(3), db.close()).await;
    Ok(())
}
