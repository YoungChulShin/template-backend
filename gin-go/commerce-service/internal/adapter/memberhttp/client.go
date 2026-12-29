package memberhttp

import (
	"context"
	"encoding/json/v2"
	"errors"
	"io"
	"log/slog"
	"net"
	"net/http"
	"net/http/httptrace"
	"strconv"
	"strings"
	"sync"
	"time"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/fault"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/order"
	"github.com/hashicorp/golang-lru/v2/expirable"
	"go.opentelemetry.io/otel/propagation"
)

type Config struct {
	URL                                        string
	ConnectTimeout, ResponseTimeout, RetryWait time.Duration
	Retries, MaxConcurrent, CacheSize          int
	CacheTTL                                   time.Duration
	Breaker                                    BreakerConfig
}

type Client struct {
	config  Config
	http    *http.Client
	active  chan struct{}
	cache   *expirable.LRU[int64, order.Member]
	breaker breaker
}

func New(config Config, logger *slog.Logger) *Client {
	transport := &http.Transport{
		DialContext:         (&net.Dialer{Timeout: config.ConnectTimeout}).DialContext,
		TLSHandshakeTimeout: config.ConnectTimeout,
		MaxIdleConnsPerHost: config.MaxConcurrent,
		IdleConnTimeout:     90 * time.Second,
	}
	return &Client{config: config, http: &http.Client{Transport: transport, CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse }},
		active: make(chan struct{}, config.MaxConcurrent), cache: expirable.NewLRU[int64, order.Member](config.CacheSize, nil, config.CacheTTL),
		breaker: breaker{config: config.Breaker, logger: logger}}
}

func (c *Client) Close() { c.http.CloseIdleConnections() }

func (c *Client) FindMember(ctx context.Context, id int64) (order.Member, error) {
	if member, ok := c.cache.Get(id); ok {
		return member, nil
	}
	epoch, ok := c.breaker.admit(ctx, time.Now())
	if !ok {
		return order.Member{}, fault.MemberUnavailable
	}
	select {
	case c.active <- struct{}{}:
		defer func() { <-c.active }()
	default:
		c.breaker.abandon(epoch)
		return order.Member{}, fault.MemberUnavailable
	}
	start := time.Now()
	member, err := c.fetch(ctx, id)
	if ctx.Err() != nil {
		c.breaker.abandon(epoch)
		return order.Member{}, fault.MemberUnavailable
	}
	failed := err != nil && !errors.Is(err, fault.MemberNotFound)
	c.breaker.record(ctx, epoch, failed, time.Since(start), time.Now())
	if err == nil {
		c.cache.Add(id, member)
	}
	return member, err
}

func (c *Client) fetch(ctx context.Context, id int64) (order.Member, error) {
	for attempt := 0; ; attempt++ {
		value, retry, err := c.once(ctx, id)
		if !retry || attempt >= c.config.Retries {
			return value, err
		}
		timer := time.NewTimer(c.config.RetryWait)
		select {
		case <-timer.C:
		case <-ctx.Done():
			timer.Stop()
			return order.Member{}, fault.MemberUnavailable
		}
	}
}

func (c *Client) once(ctx context.Context, id int64) (order.Member, bool, error) {
	ctx, cancel := context.WithCancel(ctx)
	defer cancel()
	var timer *time.Timer
	var mu sync.Mutex
	defer func() {
		mu.Lock()
		defer mu.Unlock()
		if timer != nil {
			timer.Stop()
		}
	}()
	ctx = httptrace.WithClientTrace(ctx, &httptrace.ClientTrace{GotConn: func(httptrace.GotConnInfo) {
		mu.Lock()
		defer mu.Unlock()
		if timer == nil {
			timer = time.AfterFunc(c.config.ResponseTimeout, cancel)
		}
	}})
	url := strings.TrimRight(c.config.URL, "/") + "/api/v1/members/" + strconv.FormatInt(id, 10)
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, url, nil)
	if err != nil {
		return order.Member{}, false, fault.MemberUnavailable
	}
	propagation.TraceContext{}.Inject(ctx, propagation.HeaderCarrier(req.Header))
	response, err := c.http.Do(req)
	if err != nil {
		return order.Member{}, true, fault.MemberUnavailable
	}
	defer func() { _ = response.Body.Close() }()
	if response.StatusCode >= 500 {
		return order.Member{}, true, fault.MemberUnavailable
	}
	const responseLimit = 1 << 20
	body, err := io.ReadAll(io.LimitReader(response.Body, responseLimit+1))
	if err != nil {
		return order.Member{}, true, fault.MemberUnavailable
	}
	if len(body) > responseLimit {
		return order.Member{}, false, fault.MemberUnavailable
	}
	var envelope struct {
		Success *bool `json:"success"`
		Data    *struct {
			ID          int64  `json:"id"`
			PhoneNumber string `json:"phoneNumber"`
		} `json:"data"`
		Error *struct {
			Code string `json:"code"`
		} `json:"error"`
	}
	if err := json.Unmarshal(body, &envelope); err != nil || envelope.Success == nil {
		return order.Member{}, false, fault.MemberUnavailable
	}
	if response.StatusCode == http.StatusNotFound && !*envelope.Success && envelope.Error != nil && envelope.Error.Code == "MEMBER_NOT_FOUND" {
		return order.Member{}, false, fault.MemberNotFound
	}
	if response.StatusCode != http.StatusOK || !*envelope.Success || envelope.Error != nil || envelope.Data == nil ||
		envelope.Data.ID != id || strings.TrimSpace(envelope.Data.PhoneNumber) == "" {
		return order.Member{}, false, fault.MemberUnavailable
	}
	return order.Member{ID: id, PhoneNumber: envelope.Data.PhoneNumber}, false, nil
}
