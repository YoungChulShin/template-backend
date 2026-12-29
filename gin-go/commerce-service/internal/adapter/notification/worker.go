package notification

import (
	"context"
	"log/slog"
	"sync"

	app "github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/app/order"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/order"
	"go.opentelemetry.io/otel/trace"
)

type Worker struct {
	mu      sync.Mutex
	closed  bool
	active  chan struct{}
	members app.MemberLookup
	logger  *slog.Logger
	pending sync.WaitGroup
	ctx     context.Context
	cancel  context.CancelFunc
}

func New(limit int, members app.MemberLookup, logger *slog.Logger) *Worker {
	ctx, cancel := context.WithCancel(context.Background())
	return &Worker{active: make(chan struct{}, limit), members: members, logger: logger, ctx: ctx, cancel: cancel}
}

func (w *Worker) Submit(ctx context.Context, event order.Notification) {
	select {
	case w.active <- struct{}{}:
	case <-w.ctx.Done():
		return
	}
	w.mu.Lock()
	defer w.mu.Unlock()
	if w.closed {
		<-w.active
		return
	}
	w.pending.Go(func() {
		defer func() { <-w.active }()
		span := trace.SpanContextFromContext(ctx)
		ctx := trace.ContextWithSpanContext(w.ctx, span)
		if _, err := w.members.FindMember(ctx, event.MemberID); err != nil {
			w.logger.WarnContext(ctx, "주문 알림을 보내지 못했습니다", "order_id", event.OrderID)
			return
		}
		channel := "알림톡"
		if event.Status == order.Canceled {
			channel = "문자"
		}
		w.logger.InfoContext(ctx, "주문 알림을 보냈습니다", "order_id", event.OrderID, "notification_type", channel)
	})
}

func (w *Worker) Shutdown(ctx context.Context) error {
	defer w.cancel()
	w.mu.Lock()
	w.closed = true
	w.mu.Unlock()
	done := make(chan struct{})
	go func() { w.pending.Wait(); close(done) }()
	select {
	case <-done:
		return nil
	case <-ctx.Done():
		return ctx.Err()
	}
}
