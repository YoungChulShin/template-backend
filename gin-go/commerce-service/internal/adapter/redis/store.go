package redis

import (
	"context"
	"crypto/rand"
	"encoding/hex"
	"encoding/json"
	jsonv2 "encoding/json/v2"
	"fmt"
	"log/slog"
	"strconv"
	"time"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/fault"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/product"
	redis "github.com/redis/go-redis/v9"
)

type Store struct {
	client      *redis.Client
	logger      *slog.Logger
	commandTime time.Duration
	detailTTL   time.Duration
	requestTTL  time.Duration
}

func New(addr, password string, database int, connectTime, commandTime, detailTTL, requestTTL time.Duration, logger *slog.Logger) *Store {
	redis.SetLogger(redisLogger{logger})
	client := redis.NewClient(&redis.Options{
		Addr: addr, Password: password, DB: database, DialTimeout: connectTime, ReadTimeout: commandTime, WriteTimeout: commandTime,
		PoolTimeout: commandTime, ContextTimeoutEnabled: true, MaxRetries: -1, DialerRetries: 1,
	})
	return &Store{client, logger, commandTime, detailTTL, requestTTL}
}

func (s *Store) Close() error { return s.client.Close() }

func detailKey(id int64) string {
	return "commerce:cache:productDetail:" + strconv.FormatInt(id, 10)
}

type cacheEntry struct {
	ID     *int64              `json:"id"`
	Name   *string             `json:"name"`
	Price  json.RawMessage     `json:"price"`
	Stock  *int32              `json:"stockQuantity"`
	Status *product.SaleStatus `json:"saleStatus"`
}

func (s *Store) Get(ctx context.Context, id int64) (product.Product, bool) {
	ctx, cancel := context.WithTimeout(ctx, s.commandTime)
	defer cancel()
	body, err := s.client.Get(ctx, detailKey(id)).Bytes()
	if err != nil {
		if err != redis.Nil {
			s.logger.WarnContext(ctx, "상품 캐시를 읽지 못했습니다", "product_id", id)
		}
		return product.Product{}, false
	}
	var entry cacheEntry
	if err := jsonv2.Unmarshal(body, &entry); err != nil || entry.ID == nil || *entry.ID != id ||
		entry.Name == nil || product.ValidateName(*entry.Name) != nil || entry.Stock == nil || *entry.Stock < 0 ||
		entry.Status == nil || (*entry.Status != product.OnSale && *entry.Status != product.Stopped) {
		return product.Product{}, false
	}
	price, err := product.ParsePrice(string(entry.Price))
	if err != nil {
		return product.Product{}, false
	}
	return product.Product{ID: id, Name: *entry.Name, Price: price, StockQuantity: *entry.Stock, SaleStatus: *entry.Status}, true
}

func (s *Store) Put(ctx context.Context, p product.Product) {
	ctx, cancel := context.WithTimeout(ctx, s.commandTime)
	defer cancel()
	data, err := json.Marshal(cacheEntry{&p.ID, &p.Name, json.RawMessage(p.Price.String()), &p.StockQuantity, &p.SaleStatus})
	if err != nil {
		s.logger.WarnContext(ctx, "상품 캐시 값을 만들지 못했습니다", "product_id", p.ID)
		return
	}
	if err := s.client.Set(ctx, detailKey(p.ID), data, s.detailTTL).Err(); err != nil {
		s.logger.WarnContext(ctx, "상품 캐시를 저장하지 못했습니다", "product_id", p.ID)
	}
}

func (s *Store) Invalidate(ctx context.Context, ids ...int64) {
	keys := make([]string, 0, len(ids))
	for _, id := range ids {
		keys = append(keys, detailKey(id))
	}
	if len(keys) == 0 {
		return
	}
	ctx, cancel := context.WithTimeout(ctx, s.commandTime)
	defer cancel()
	if err := s.client.Del(ctx, keys...).Err(); err != nil {
		s.logger.WarnContext(ctx, "상품 캐시를 지우지 못했습니다", "product_ids", ids)
	}
}

func requestKey(memberID int64, key string) string {
	return fmt.Sprintf("commerce:order:idempotency:%d:%s", memberID, key)
}

func (s *Store) Reserve(ctx context.Context, memberID int64, key string) (string, error) {
	var raw [16]byte
	if _, err := rand.Read(raw[:]); err != nil {
		return "", fmt.Errorf("주문 요청 토큰 생성: %w", err)
	}
	token := hex.EncodeToString(raw[:])
	checkCtx, cancel := context.WithTimeout(ctx, s.commandTime)
	defer cancel()
	ok, err := s.client.SetNX(checkCtx, requestKey(memberID, key), token, s.requestTTL).Result()
	if err != nil {
		s.Release(context.WithoutCancel(ctx), memberID, key, token)
		return "", fault.IdempotencyUnavailable
	}
	if !ok {
		return "", fault.OrderDuplicated
	}
	return token, nil
}

const releaseScript = `if redis.call('GET', KEYS[1]) == ARGV[1] then
  return redis.call('DEL', KEYS[1])
end
return 0`

func (s *Store) Release(ctx context.Context, memberID int64, key, token string) {
	ctx, cancel := context.WithTimeout(ctx, s.commandTime)
	defer cancel()
	if err := s.client.Eval(ctx, releaseScript, []string{requestKey(memberID, key)}, token).Err(); err != nil {
		s.logger.WarnContext(ctx, "주문 요청 키를 지우지 못했습니다", "member_id", memberID)
	}
}

type redisLogger struct{ logger *slog.Logger }

func (l redisLogger) Printf(ctx context.Context, _ string, _ ...any) {
	l.logger.WarnContext(ctx, "Redis 연결에서 오류가 발생했습니다")
}
