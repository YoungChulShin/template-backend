package memberhttp

import (
	"context"
	"fmt"
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"sync/atomic"
	"testing"
	"time"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/fault"
	"github.com/stretchr/testify/require"
)

func testConfig(url string) Config {
	return Config{URL: url, ConnectTimeout: time.Second, ResponseTimeout: 100 * time.Millisecond, RetryWait: time.Millisecond,
		Retries: 1, MaxConcurrent: 1, CacheSize: 10, CacheTTL: time.Second,
		Breaker: BreakerConfig{Window: 4, Minimum: 2, Threshold: .5, Slow: time.Second, OpenFor: 20 * time.Millisecond, Probes: 1}}
}

func TestRetryCacheAndMissingMembers(t *testing.T) {
	var calls atomic.Int64
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		attempt := calls.Add(1)
		switch {
		case attempt == 1:
			w.WriteHeader(503)
		case r.URL.Path == "/api/v1/members/1":
			_, _ = io.WriteString(w, `{"success":true,"data":{"id":1,"phoneNumber":"010"},"error":null}`)
		default:
			w.WriteHeader(404)
			_, _ = io.WriteString(w, `{"success":false,"data":null,"error":{"code":"MEMBER_NOT_FOUND"}}`)
		}
	}))
	defer server.Close()
	client := New(testConfig(server.URL), slog.New(slog.NewTextHandler(io.Discard, nil)))
	defer client.Close()
	for range 2 {
		_, err := client.FindMember(t.Context(), 1)
		require.NoError(t, err)
	}
	require.EqualValues(t, 2, calls.Load())
	for range 5 {
		_, err := client.FindMember(t.Context(), 2)
		require.ErrorIs(t, err, fault.MemberNotFound)
	}
	require.EqualValues(t, 7, calls.Load())
}

func TestCircuitBreakerAndConcurrency(t *testing.T) {
	var calls atomic.Int64
	var recovered atomic.Bool
	hold := make(chan struct{})
	entered := make(chan struct{}, 1)
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		calls.Add(1)
		if r.URL.Path == "/api/v1/members/9" {
			entered <- struct{}{}
			select {
			case <-hold:
			case <-r.Context().Done():
			}
		}
		if !recovered.Load() {
			w.WriteHeader(503)
			return
		}
		_, _ = fmt.Fprintf(w, `{"success":true,"data":{"id":%s,"phoneNumber":"010"},"error":null}`, r.URL.Path[len("/api/v1/members/"):])
	}))
	defer server.Close()
	settings := testConfig(server.URL)
	settings.Retries = 0
	settings.Breaker.OpenFor = 80 * time.Millisecond
	client := New(settings, slog.New(slog.NewTextHandler(io.Discard, nil)))
	defer client.Close()
	for range 2 {
		_, err := client.FindMember(t.Context(), 1)
		require.ErrorIs(t, err, fault.MemberUnavailable)
	}
	_, err := client.FindMember(t.Context(), 1)
	require.ErrorIs(t, err, fault.MemberUnavailable)
	require.EqualValues(t, 2, calls.Load())
	recovered.Store(true)
	require.Eventually(t, func() bool { _, err := client.FindMember(t.Context(), 3); return err == nil }, time.Second, 20*time.Millisecond)
	require.EqualValues(t, 3, calls.Load())

	ctx, cancel := context.WithCancel(t.Context())
	defer cancel()
	result := make(chan error, 1)
	go func() { _, err := client.FindMember(ctx, 9); result <- err }()
	select {
	case <-entered:
	case <-time.After(time.Second):
		t.Fatal("회원 조회가 시작되지 않았습니다")
	}
	_, err = client.FindMember(t.Context(), 4)
	require.ErrorIs(t, err, fault.MemberUnavailable)
	require.EqualValues(t, 4, calls.Load())
	close(hold)
	require.NoError(t, <-result)
}

func TestBreakerCountsFailuresAndSlowCallsSeparately(t *testing.T) {
	b := breaker{config: BreakerConfig{Window: 4, Minimum: 4, Threshold: .5, Slow: time.Second, OpenFor: time.Second, Probes: 2},
		logger: slog.New(slog.NewTextHandler(io.Discard, nil))}
	now := time.Now()
	for _, result := range []struct {
		failed  bool
		elapsed time.Duration
	}{
		{true, time.Millisecond}, {false, time.Second}, {false, time.Millisecond}, {false, time.Millisecond},
	} {
		epoch, ok := b.admit(t.Context(), now)
		require.True(t, ok)
		b.record(t.Context(), epoch, result.failed, result.elapsed, now)
	}
	epoch, ok := b.admit(t.Context(), now)
	require.True(t, ok)
	b.record(t.Context(), epoch, true, time.Second, now)
	_, ok = b.admit(t.Context(), now)
	require.False(t, ok)
	now = now.Add(time.Second)
	first, ok := b.admit(t.Context(), now)
	require.True(t, ok)
	second, ok := b.admit(t.Context(), now)
	require.True(t, ok)
	_, ok = b.admit(t.Context(), now)
	require.False(t, ok)
	b.record(t.Context(), first, false, time.Millisecond, now)
	_, ok = b.admit(t.Context(), now)
	require.False(t, ok)
	b.record(t.Context(), second, false, time.Millisecond, now)
	_, ok = b.admit(t.Context(), now)
	require.True(t, ok)
}

func TestResponseBodyTimeout(t *testing.T) {
	var calls atomic.Int64
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		calls.Add(1)
		_, _ = io.WriteString(w, `{"success":true,`)
		w.(http.Flusher).Flush()
		<-r.Context().Done()
	}))
	defer server.Close()
	cfg := testConfig(server.URL)
	cfg.ResponseTimeout = 30 * time.Millisecond
	client := New(cfg, slog.New(slog.NewTextHandler(io.Discard, nil)))
	defer client.Close()
	_, err := client.FindMember(t.Context(), 1)
	require.ErrorIs(t, err, fault.MemberUnavailable)
	require.EqualValues(t, 2, calls.Load())
}
