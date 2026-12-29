package main

import (
	"bytes"
	"context"
	"database/sql"
	"encoding/json"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"os"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	driver "github.com/go-sql-driver/mysql"
	dockercontainer "github.com/moby/moby/api/types/container"
	redis "github.com/redis/go-redis/v9"
	"github.com/stretchr/testify/require"
	tc "github.com/testcontainers/testcontainers-go"
	tcmysql "github.com/testcontainers/testcontainers-go/modules/mysql"
	"github.com/testcontainers/testcontainers-go/wait"
)

type api struct {
	base   string
	client *http.Client
}

func (a api) send(t *testing.T, method, path, body string, member int64, key string) (int, map[string]any) {
	t.Helper()
	req, err := http.NewRequestWithContext(t.Context(), method, a.base+path, bytes.NewBufferString(body))
	require.NoError(t, err)
	if body != "" {
		req.Header.Set("Content-Type", "application/json")
	}
	if member != 0 {
		req.Header.Set("User-Id", fmt.Sprint(member))
	}
	if key != "" {
		req.Header.Set("Idempotency-Key", key)
	}
	res, err := a.client.Do(req)
	require.NoError(t, err)
	defer func() { _ = res.Body.Close() }()
	require.Len(t, res.Header.Get("Trace-Id"), 32)
	var result map[string]any
	decoder := json.NewDecoder(res.Body)
	decoder.UseNumber()
	require.NoError(t, decoder.Decode(&result))
	return res.StatusCode, result
}
func mustStatus(t *testing.T, a api, want int, method, path, body string, member int64, key string) map[string]any {
	t.Helper()
	status, result := a.send(t, method, path, body, member, key)
	require.Equal(t, want, status, result)
	return result
}
func field(result map[string]any, name string) any { return result["data"].(map[string]any)[name] }
func errorCode(result map[string]any) any          { return result["error"].(map[string]any)["code"] }

func TestCommerceHTTP(t *testing.T) {
	mysqlContainer, err := tcmysql.Run(t.Context(), "mysql:8.4", tcmysql.WithDatabase("commerce"), tcmysql.WithUsername("commerce"), tcmysql.WithPassword("commerce"), tc.WithCmd("--default-time-zone=+09:00"),
		tc.WithHostConfigModifier(func(cfg *dockercontainer.HostConfig) {
			cfg.Tmpfs = map[string]string{"/var/lib/mysql": "size=384m"}
		}),
	)
	tc.CleanupContainer(t, mysqlContainer)
	require.NoError(t, err)
	dsn, err := mysqlContainer.ConnectionString(t.Context(), "parseTime=true")
	require.NoError(t, err)
	mysqlConfig, err := driver.ParseDSN(dsn)
	require.NoError(t, err)
	sqlDB, err := sql.Open("mysql", dsn)
	require.NoError(t, err)
	defer func() { _ = sqlDB.Close() }()
	redisContainer, err := tc.Run(t.Context(), "redis:8-alpine", tc.WithExposedPorts("6379/tcp"), tc.WithWaitStrategy(wait.ForListeningPort("6379/tcp")))
	tc.CleanupContainer(t, redisContainer)
	require.NoError(t, err)
	redisAddr, err := redisContainer.PortEndpoint(t.Context(), "6379/tcp", "")
	require.NoError(t, err)
	redisDB := redis.NewClient(&redis.Options{Addr: redisAddr, DB: 1})
	defer func() { _ = redisDB.Close() }()
	var memberCalls atomic.Int64
	members := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		memberCalls.Add(1)
		if r.URL.Path != "/api/v1/members/1" {
			w.WriteHeader(404)
			_, _ = io.WriteString(w, `{"success":false,"data":null,"error":{"code":"MEMBER_NOT_FOUND"}}`)
			return
		}
		_, _ = io.WriteString(w, `{"success":true,"data":{"id":1,"phoneNumber":"01012345678"},"error":null}`)
	}))
	defer members.Close()
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	require.NoError(t, err)
	addr := listener.Addr().String()
	require.NoError(t, listener.Close())
	for name, value := range map[string]string{"HTTP_ADDR": addr, "DB_WRITER_ADDR": mysqlConfig.Addr, "DB_READER_ADDR": "",
		"DB_NAME": "commerce", "DB_USER": "commerce", "DB_PASSWORD": "commerce", "REDIS_ADDR": redisAddr, "REDIS_DB": "1", "MEMBER_URL": members.URL, "DB_TRANSACTION_TIMEOUT": "2s", "DB_POOL_WAIT": "700ms", "DB_READER_MAX_OPEN": "1"} {
		t.Setenv(name, value)
	}
	ctx, cancel := context.WithCancel(t.Context())
	done := make(chan error, 1)
	go func() { done <- run(ctx) }()
	t.Cleanup(func() { cancel(); require.NoError(t, <-done) })
	client := api{"http://" + addr, &http.Client{Timeout: 8 * time.Second}}
	require.Eventually(t, func() bool {
		resp, err := client.client.Get(client.base + "/actuator/health")
		if err != nil {
			return false
		}
		_ = resp.Body.Close()
		return resp.StatusCode == 200
	}, 10*time.Second, 50*time.Millisecond)

	admin := "/api/v1/admin/products"
	products := "/api/v1/products"
	orders := "/api/v1/orders"
	first := mustStatus(t, client, 201, "POST", admin, `{"name":"원래 이름","price":21.50,"stockQuantity":3}`, 0, "")
	id := field(first, "id").(json.Number).String()
	var createdAt, updatedAt time.Time
	require.NoError(t, sqlDB.QueryRowContext(t.Context(), "SELECT created_at, updated_at FROM products WHERE id = ?", id).Scan(&createdAt, &updatedAt))
	require.Equal(t, createdAt, updatedAt)
	require.WithinDuration(t, time.Now().UTC(), createdAt, 10*time.Second)
	var dbTimeZone string
	require.NoError(t, sqlDB.QueryRowContext(t.Context(), "SELECT @@session.time_zone").Scan(&dbTimeZone))
	require.Equal(t, "+09:00", dbTimeZone)
	productPath := products + "/" + id
	adminPath := admin + "/" + id
	mustStatus(t, client, 400, "POST", admin, `{"name":"상품","price":1.005,"stockQuantity":2}`, 0, "")
	mustStatus(t, client, 400, "POST", admin, `{"name":"상품","price":1,"stockQuantity":1.0}`, 0, "")
	mustStatus(t, client, 400, "POST", admin, `{"name":"상품","price":1,"stockQuantity":1e0}`, 0, "")
	mustStatus(t, client, 200, "GET", productPath, "", 0, "")
	cacheKey := "commerce:cache:productDetail:" + id
	cached, err := redisDB.Exists(t.Context(), cacheKey).Result()
	require.NoError(t, err)
	require.EqualValues(t, 1, cached)
	sharedRedis := redis.NewClient(&redis.Options{Addr: redisAddr, DB: 0})
	defer func() { _ = sharedRedis.Close() }()
	exists, err := sharedRedis.Exists(t.Context(), cacheKey).Result()
	require.NoError(t, err)
	require.Zero(t, exists)
	require.NoError(t, redisDB.Set(t.Context(), cacheKey, `{"stockQuantity":1}`, time.Minute).Err())
	require.Equal(t, json.Number("3"), field(mustStatus(t, client, 200, "GET", productPath, "", 0, ""), "stockQuantity"))

	orderBody := fmt.Sprintf(`{"items":[{"productId":%s,"quantity":1},{"productId":%s,"quantity":2}]}`, id, id)
	missing := mustStatus(t, client, 404, "POST", orders, orderBody, 2, "missing")
	require.Equal(t, "ORDER_MEMBER_NOT_FOUND", errorCode(missing))
	for range 2 {
		require.Equal(t, "ORDER_MEMBER_NOT_FOUND", errorCode(mustStatus(t, client, 404, "POST", orders, orderBody, 2, "missing")))
	}
	placed := mustStatus(t, client, 201, "POST", orders, orderBody, 1, "placed")
	orderID := field(placed, "orderId").(json.Number).String()
	require.Equal(t, "ORDER_REQUEST_DUPLICATED", errorCode(mustStatus(t, client, 409, "POST", orders, orderBody, 1, "placed")))
	require.Equal(t, json.Number("0"), field(mustStatus(t, client, 200, "GET", productPath, "", 0, ""), "stockQuantity"))
	patch := mustStatus(t, client, 200, "PATCH", adminPath, `{"name":"바뀐 이름","price":0}`, 0, "")
	require.Equal(t, json.Number("0"), field(patch, "price"))
	var afterCreate, afterUpdate time.Time
	require.NoError(t, sqlDB.QueryRowContext(t.Context(), "SELECT created_at, updated_at FROM products WHERE id = ?", id).Scan(&afterCreate, &afterUpdate))
	require.Equal(t, createdAt, afterCreate)
	require.True(t, afterUpdate.After(updatedAt))

	detail := mustStatus(t, client, 200, "GET", orders+"/"+orderID, "", 1, "")
	require.Equal(t, json.Number("64.5"), field(detail, "totalAmount"))
	items := field(detail, "items").([]any)
	require.Len(t, items, 2)
	require.Equal(t, "원래 이름", items[0].(map[string]any)["productName"])
	require.Equal(t, "ORDER_NOT_FOUND", errorCode(mustStatus(t, client, 404, "GET", orders+"/"+orderID, "", 2, "")))
	require.Equal(t, json.Number("1"), field(mustStatus(t, client, 200, "GET", orders+"?size=1", "", 1, ""), "totalElements"))
	mustStatus(t, client, 200, "GET", "/api/v1/admin/orders?size=1", "", 0, "")
	mustStatus(t, client, 200, "DELETE", adminPath, "", 0, "")
	mustStatus(t, client, 404, "GET", productPath, "", 0, "")
	mustStatus(t, client, 200, "POST", orders+"/"+orderID+"/cancel", "", 1, "")
	var stock int
	require.NoError(t, sqlDB.QueryRowContext(t.Context(), "SELECT stock_quantity FROM products WHERE id = ?", id).Scan(&stock))
	require.Equal(t, 3, stock)
	require.Equal(t, "ORDER_STATUS_NOT_ALLOWED", errorCode(mustStatus(t, client, 409, "POST", orders+"/"+orderID+"/cancel", "", 1, "")))
	require.EqualValues(t, 4, memberCalls.Load())

	t.Run("주문 저장 실패 시 재고와 요청 키 복원", func(t *testing.T) {
		created := mustStatus(t, client, 201, "POST", admin, `{"name":"재고 검증","price":2,"stockQuantity":2}`, 0, "")
		id := field(created, "id").(json.Number).String()
		body := fmt.Sprintf(`{"items":[{"productId":%s,"quantity":1}]}`, id)
		_, err := sqlDB.ExecContext(t.Context(), "RENAME TABLE order_items TO hidden_order_items")
		require.NoError(t, err)
		injected := true
		defer func() {
			if injected {
				_, _ = sqlDB.Exec("RENAME TABLE hidden_order_items TO order_items")
			}
		}()
		require.Equal(t, "INTERNAL_ERROR", errorCode(mustStatus(t, client, 500, "POST", orders, body, 1, "rollback")))
		require.Equal(t, json.Number("2"), field(mustStatus(t, client, 200, "GET", products+"/"+id, "", 0, ""), "stockQuantity"))
		var count int
		require.NoError(t, sqlDB.QueryRowContext(t.Context(), "SELECT COUNT(*) FROM orders").Scan(&count))
		require.Equal(t, 1, count)
		_, err = sqlDB.ExecContext(t.Context(), "RENAME TABLE hidden_order_items TO order_items")
		require.NoError(t, err)
		injected = false
		mustStatus(t, client, 201, "POST", orders, body, 1, "rollback")
	})
	t.Run("동일 키 동시 시도와 재고 제한", func(t *testing.T) {
		created := mustStatus(t, client, 201, "POST", admin, `{"name":"동시 주문 테스트","price":2,"stockQuantity":5}`, 0, "")
		id := field(created, "id").(json.Number).String()
		body := fmt.Sprintf(`{"items":[{"productId":%s,"quantity":1}]}`, id)
		require.ElementsMatch(t, []int{201, 409}, parallelOrders(t, client, orders, body, []string{"same-key", "same-key"}))
		keys := make([]string, 8)
		for index := range keys {
			keys[index] = fmt.Sprintf("stock-%d", index)
		}
		got := parallelOrders(t, client, orders, body, keys)
		require.ElementsMatch(t, []int{201, 201, 201, 201, 409, 409, 409, 409}, got)
		require.Equal(t, json.Number("0"), field(mustStatus(t, client, 200, "GET", products+"/"+id, "", 0, ""), "stockQuantity"))
	})
	t.Run("동시에 취소해도 재고는 한 번 복원", func(t *testing.T) {
		created := mustStatus(t, client, 201, "POST", admin, `{"name":"동시 취소 테스트","price":2,"stockQuantity":3}`, 0, "")
		id := field(created, "id").(json.Number).String()
		body := fmt.Sprintf(`{"items":[{"productId":%s,"quantity":1}]}`, id)
		order := mustStatus(t, client, 201, "POST", orders, body, 1, "cancel-race")
		path := orders + "/" + field(order, "orderId").(json.Number).String() + "/cancel"
		require.ElementsMatch(t, []int{200, 409}, parallelOrders(t, client, path, "", []string{"", ""}))
		require.Equal(t, json.Number("3"), field(mustStatus(t, client, 200, "GET", products+"/"+id, "", 0, ""), "stockQuantity"))
	})
	t.Run("주문은 캐시 재고를 쓰지 않음", func(t *testing.T) {
		created := mustStatus(t, client, 201, "POST", admin, `{"name":"재고 없음","price":2,"stockQuantity":0}`, 0, "")
		id := field(created, "id").(json.Number).String()
		cache := fmt.Sprintf(`{"id":%s,"name":"재고 없음","price":2,"stockQuantity":100,"saleStatus":"ON_SALE"}`, id)
		require.NoError(t, redisDB.Set(t.Context(), "commerce:cache:productDetail:"+id, cache, time.Minute).Err())
		require.Equal(t, json.Number("100"), field(mustStatus(t, client, 200, "GET", products+"/"+id, "", 0, ""), "stockQuantity"))
		body := fmt.Sprintf(`{"items":[{"productId":%s,"quantity":1}]}`, id)
		require.Equal(t, "INSUFFICIENT_STOCK", errorCode(mustStatus(t, client, 409, "POST", orders, body, 1, "fake-stock")))
	})
	t.Run("DB 잠금 중단과 reader 풀 포화", func(t *testing.T) {
		created := mustStatus(t, client, 201, "POST", admin, `{"name":"잠금 확인","price":2,"stockQuantity":1}`, 0, "")
		id := field(created, "id").(json.Number).String()
		lock, err := sqlDB.Conn(t.Context())
		require.NoError(t, err)
		defer func() { _ = lock.Close() }()
		_, err = lock.ExecContext(t.Context(), "LOCK TABLES products WRITE")
		require.NoError(t, err)
		locked := true
		defer func() {
			if locked {
				_, _ = lock.ExecContext(t.Context(), "UNLOCK TABLES")
			}
		}()

		start := time.Now()
		require.Equal(t, "SERVICE_UNAVAILABLE", errorCode(mustStatus(t, client, 503, "PATCH", admin+"/"+id, `{"name":"잠금 확인","price":0}`, 0, "")))
		require.Less(t, time.Since(start), 8*time.Second)
		var waiting int
		require.NoError(t, sqlDB.QueryRowContext(t.Context(),
			"SELECT COUNT(*) FROM information_schema.PROCESSLIST WHERE ID <> CONNECTION_ID() AND STATE LIKE 'Waiting for table metadata lock'").Scan(&waiting))
		require.Zero(t, waiting)

		first := make(chan int, 1)
		go func() {
			resp, err := client.client.Get(client.base + products)
			if err != nil {
				first <- 0
				return
			}
			_ = resp.Body.Close()
			first <- resp.StatusCode
		}()
		require.Eventually(t, func() bool {
			var total int
			err := sqlDB.QueryRowContext(t.Context(),
				"SELECT COUNT(*) FROM information_schema.PROCESSLIST WHERE ID <> CONNECTION_ID() AND STATE LIKE 'Waiting for table metadata lock'").Scan(&total)
			return err == nil && total == 1
		}, time.Second, 20*time.Millisecond)
		start = time.Now()
		mustStatus(t, client, 503, "GET", products, "", 0, "")
		require.GreaterOrEqual(t, time.Since(start), 650*time.Millisecond)
		_, err = lock.ExecContext(t.Context(), "UNLOCK TABLES")
		require.NoError(t, err)
		locked = false
		require.Equal(t, 200, <-first)
		mustStatus(t, client, 200, "GET", products, "", 0, "")
	})

	t.Run("Redis가 없어도 상품 조회는 정상", func(t *testing.T) {
		stop := time.Second
		require.NoError(t, redisContainer.Stop(t.Context(), &stop))
		created := mustStatus(t, client, 201, "POST", admin, `{"name":"캐시 장애 테스트","price":10,"stockQuantity":5}`, 0, "")
		id := field(created, "id").(json.Number).String()
		mustStatus(t, client, 200, "GET", products+"/"+id, "", 0, "")
		body := fmt.Sprintf(`{"items":[{"productId":%s,"quantity":1}]}`, id)
		require.Equal(t, "ORDER_IDEMPOTENCY_UNAVAILABLE", errorCode(mustStatus(t, client, 503, "POST", orders, body, 1, "cache-down")))
	})

	openAPI, err := client.client.Get(client.base + "/openapi.yaml")
	require.NoError(t, err)
	defer func() { _ = openAPI.Body.Close() }()
	require.Equal(t, 200, openAPI.StatusCode)
	provided, err := io.ReadAll(openAPI.Body)
	require.NoError(t, err)
	spec, err := os.ReadFile("../../../../docs/api/commerce.yaml")
	if err == nil {
		require.Equal(t, spec, provided)
	} else {
		require.ErrorIs(t, err, os.ErrNotExist)
	}
}

func parallelOrders(t *testing.T, a api, path, body string, keys []string) []int {
	t.Helper()
	type outcome struct {
		status int
		err    error
	}
	results := make(chan outcome, len(keys))
	start := make(chan struct{})
	for _, key := range keys {
		go func() {
			<-start
			req, err := http.NewRequestWithContext(t.Context(), http.MethodPost, a.base+path, strings.NewReader(body))
			if err != nil {
				results <- outcome{err: err}
				return
			}
			req.Header.Set("Content-Type", "application/json")
			req.Header.Set("User-Id", "1")
			req.Header.Set("Idempotency-Key", key)
			response, err := a.client.Do(req)
			if err != nil {
				results <- outcome{err: err}
				return
			}
			_, err = io.Copy(io.Discard, response.Body)
			_ = response.Body.Close()
			results <- outcome{response.StatusCode, err}
		}()
	}
	close(start)
	got := make([]int, 0, len(keys))
	for range keys {
		result := <-results
		require.NoError(t, result.err)
		got = append(got, result.status)
	}
	return got
}
