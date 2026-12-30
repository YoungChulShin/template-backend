use anyhow::Result;
use async_trait::async_trait;
use commerce_core::{MemberLookup, NoticeKind, Notifications};
use common::{
    http::{self, Trace},
    limit,
};
use serde_json::json;
use std::sync::Arc;
use tokio::sync::Semaphore;
use tokio_util::task::TaskTracker;

pub struct DummyNotifications {
    members: Arc<dyn MemberLookup>,
    permits: Arc<Semaphore>,
    tasks: TaskTracker,
}

impl DummyNotifications {
    pub fn new(members: Arc<dyn MemberLookup>, tasks: TaskTracker) -> Result<Self> {
        Ok(Self {
            members,
            tasks,
            permits: Arc::new(Semaphore::new(
                limit("NOTIFICATION_MAX_IN_FLIGHT", 100)? as usize
            )),
        })
    }
}

#[async_trait]
impl Notifications for DummyNotifications {
    async fn enqueue(&self, kind: NoticeKind, order: i64, member: i64, traceparent: String) {
        let Ok(permit) = self.permits.clone().acquire_owned().await else {
            return;
        };
        let members = self.members.clone();
        self.tasks.spawn(async move {
            let _permit = permit;
            let trace = Trace::continue_from(&traceparent);
            let name = match kind {
                NoticeKind::Placed => "ORDER_PLACED",
                NoticeKind::Canceled => "ORDER_CANCELED",
                NoticeKind::Shipped => "ORDER_SHIPPED",
            };
            let fields = json!({"order_id": order, "notification_type": name});
            match members.lookup(member, &trace.outbound()).await {
                Ok(contact) if !contact.phone_number.is_empty() => http::log(
                    "commerce-service",
                    Some(&trace),
                    "INFO",
                    "주문 알림을 처리했습니다",
                    fields,
                ),
                _ => http::log(
                    "commerce-service",
                    Some(&trace),
                    "WARN",
                    "주문 알림을 처리하지 못했습니다",
                    fields,
                ),
            }
        });
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use commerce_core::{Error, MemberContact};
    use std::time::Duration;
    use tokio::{sync::Notify, time::timeout};

    struct WaitingMember {
        started: Arc<Notify>,
        ready: Arc<Notify>,
    }

    #[async_trait]
    impl MemberLookup for WaitingMember {
        async fn lookup(&self, _member: i64, _traceparent: &str) -> Result<MemberContact, Error> {
            self.started.notify_one();
            self.ready.notified().await;
            Ok(MemberContact {
                phone_number: "0".into(),
            })
        }
    }

    #[tokio::test]
    async fn enqueue_waits_for_capacity_but_not_for_the_notification() {
        let started = Arc::new(Notify::new());
        let ready = Arc::new(Notify::new());
        let tracker = TaskTracker::new();
        let queue = Arc::new(DummyNotifications {
            members: Arc::new(WaitingMember {
                started: started.clone(),
                ready: ready.clone(),
            }),
            permits: Arc::new(Semaphore::new(1)),
            tasks: tracker.clone(),
        });
        timeout(
            Duration::from_secs(1),
            queue.enqueue(NoticeKind::Placed, 1, 1, String::new()),
        )
        .await
        .unwrap();
        timeout(Duration::from_secs(1), started.notified())
            .await
            .unwrap();

        let waiting = tokio::spawn(async move {
            queue
                .enqueue(NoticeKind::Canceled, 1, 1, String::new())
                .await;
        });
        tokio::time::sleep(Duration::from_millis(30)).await;
        assert!(!waiting.is_finished());
        ready.notify_one();
        timeout(Duration::from_secs(1), waiting)
            .await
            .unwrap()
            .unwrap();
        timeout(Duration::from_secs(1), started.notified())
            .await
            .unwrap();

        ready.notify_one();
        tracker.close();
        timeout(Duration::from_secs(1), tracker.wait())
            .await
            .unwrap();
    }
}
