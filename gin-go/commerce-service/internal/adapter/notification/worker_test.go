package notification

import (
	"context"
	"io"
	"log/slog"
	"testing"
	"time"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/order"
)

type waitingMembers struct {
	enter   chan int64
	release chan struct{}
}

func (m waitingMembers) FindMember(ctx context.Context, id int64) (order.Member, error) {
	m.enter <- id
	select {
	case <-m.release:
		return order.Member{ID: id, PhoneNumber: "010"}, nil
	case <-ctx.Done():
		return order.Member{}, ctx.Err()
	}
}
func TestNotificationBackpressureAndDrain(t *testing.T) {
	members := waitingMembers{make(chan int64, 2), make(chan struct{})}
	worker := New(1, members, slog.New(slog.NewTextHandler(io.Discard, nil)))
	worker.Submit(t.Context(), order.Notification{OrderID: 1, MemberID: 1, Status: order.Ordered})
	select {
	case id := <-members.enter:
		if id != 1 {
			t.Fatalf("첫 회원 %d", id)
		}
	case <-time.After(time.Second):
		t.Fatal("첫 알림이 시작되지 않았습니다")
	}
	submitted := make(chan struct{})
	go func() {
		worker.Submit(t.Context(), order.Notification{OrderID: 2, MemberID: 2, Status: order.Canceled})
		close(submitted)
	}()
	select {
	case <-submitted:
		t.Fatal("알림 한도에 닿았는데 기다리지 않았습니다")
	case <-time.After(30 * time.Millisecond):
	}
	members.release <- struct{}{}
	select {
	case id := <-members.enter:
		if id != 2 {
			t.Fatalf("두 번째 회원 %d", id)
		}
	case <-time.After(time.Second):
		t.Fatal("두 번째 알림이 시작되지 않았습니다")
	}
	<-submitted
	shutdown := make(chan error, 1)
	ctx, cancel := context.WithTimeout(t.Context(), time.Second)
	defer cancel()
	go func() { shutdown <- worker.Shutdown(ctx) }()
	select {
	case err := <-shutdown:
		t.Fatalf("실행 중인 알림을 기다리지 않았습니다: %v", err)
	case <-time.After(30 * time.Millisecond):
	}
	members.release <- struct{}{}
	if err := <-shutdown; err != nil {
		t.Fatal(err)
	}
}
