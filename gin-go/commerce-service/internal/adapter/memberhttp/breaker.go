package memberhttp

import (
	"context"
	"log/slog"
	"sync"
	"time"
)

type BreakerConfig struct {
	Window    int
	Minimum   int
	Threshold float64
	Slow      time.Duration
	OpenFor   time.Duration
	Probes    int
}

type observation struct{ failed, slow bool }

type breakerState uint8

const (
	closed breakerState = iota
	open
	halfOpen
)

type breaker struct {
	mu                     sync.Mutex
	config                 BreakerConfig
	logger                 *slog.Logger
	state                  breakerState
	epoch                  uint64
	until                  time.Time
	results                []observation
	next                   int
	failures, slow, issued int
}

func (b *breaker) admit(ctx context.Context, now time.Time) (uint64, bool) {
	b.mu.Lock()
	defer b.mu.Unlock()
	if b.state == open {
		if now.Before(b.until) {
			return 0, false
		}
		b.transition(ctx, halfOpen, now)
	}
	if b.state == halfOpen {
		if b.issued >= b.config.Probes {
			return 0, false
		}
		b.issued++
	}
	return b.epoch, true
}

func (b *breaker) abandon(epoch uint64) {
	b.mu.Lock()
	defer b.mu.Unlock()
	if b.epoch == epoch && b.state == halfOpen {
		b.issued--
	}
}

func (b *breaker) record(ctx context.Context, epoch uint64, failed bool, elapsed time.Duration, now time.Time) {
	b.mu.Lock()
	defer b.mu.Unlock()
	if epoch != b.epoch {
		return
	}
	limit := b.config.Window
	if b.state == halfOpen {
		limit = b.config.Probes
	}
	result := observation{failed, elapsed >= b.config.Slow}
	if len(b.results) == limit {
		old := b.results[b.next]
		if old.failed {
			b.failures--
		}
		if old.slow {
			b.slow--
		}
		b.results[b.next] = result
	} else {
		b.results = append(b.results, result)
	}
	b.next = (b.next + 1) % limit
	if result.failed {
		b.failures++
	}
	if result.slow {
		b.slow++
	}
	minimum := b.config.Minimum
	if b.state == halfOpen {
		minimum = b.config.Probes
	}
	if len(b.results) < minimum {
		return
	}
	count := float64(len(b.results))
	if float64(b.failures)/count >= b.config.Threshold || float64(b.slow)/count >= b.config.Threshold {
		b.transition(ctx, open, now)
	} else if b.state == halfOpen {
		b.transition(ctx, closed, now)
	}
}

func (b *breaker) transition(ctx context.Context, next breakerState, now time.Time) {
	b.state = next
	b.epoch++
	b.results = b.results[:0]
	b.next, b.failures, b.slow, b.issued = 0, 0, 0, 0
	if next == open {
		b.until = now.Add(b.config.OpenFor)
	}
	b.logger.WarnContext(ctx, "회원 호출 서킷 브레이커 상태가 바뀌었습니다", "state", [...]string{"CLOSED", "OPEN", "HALF_OPEN"}[next])
}
