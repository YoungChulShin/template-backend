package main

import (
	"context"
	"database/sql"
	"errors"
	"fmt"
	"net"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"

	"github.com/gin-gonic/gin"
	"github.com/pressly/goose/v3"
	sdktrace "go.opentelemetry.io/otel/sdk/trace"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/db/migrations"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/adapter/memberhttp"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/adapter/mysql"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/adapter/notification"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/adapter/redis"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/adapter/web"
	apporder "github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/app/order"
	appproduct "github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/app/product"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/platform/config"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/platform/logging"
)

func main() {
	gin.SetMode(gin.ReleaseMode)
	ctx, stop := signal.NotifyContext(context.Background(), syscall.SIGTERM, os.Interrupt)
	defer stop()
	if err := run(ctx); err != nil {
		logging.New(os.Stdout, false).Error("상품·주문 서비스 실행 실패", "error", err.Error())
		os.Exit(1)
	}
}

func run(ctx context.Context) (runErr error) {
	cfg, err := config.Load()
	if err != nil {
		return err
	}

	logger := logging.New(os.Stdout, cfg.LogText)
	traces := sdktrace.NewTracerProvider()
	options := web.RequestOptions{
		Logger: logger, Tracer: traces.Tracer("commerce-service"),
		MaxConcurrent: cfg.MaxConcurrent, MaxBodyBytes: cfg.MaxBodyBytes,
		LogBodyBytes: cfg.LogBodyBytes, LogBodyRunes: cfg.LogBodyRunes, MaskedFields: cfg.MaskedFields,
	}

	writerConfig := mysql.PoolConfig{
		Address: cfg.DBWriterAddr, User: cfg.DBUser, Password: cfg.DBPassword,
		Database: cfg.DBName, ConnectTimeout: cfg.DBConnectTime,
		IOTimeout: cfg.DBIOTimeout, MaxOpen: cfg.DBWriterMaxOpen, Logger: logger,
	}
	writer, err := mysql.Open(ctx, writerConfig)
	if err != nil {
		return fmt.Errorf("writer 시작: %w", err)
	}
	defer closePool(writer, "writer", &runErr)

	readerConfig := writerConfig
	readerConfig.Address = cfg.DBReaderAddr
	readerConfig.MaxOpen = cfg.DBReaderMaxOpen
	readerConfig.ReadOnly = true
	reader, err := mysql.Open(ctx, readerConfig)
	if err != nil {
		return fmt.Errorf("reader 시작: %w", err)
	}
	defer closePool(reader, "reader", &runErr)

	if cfg.DBRunMigrations {
		if err := migrate(ctx, writerConfig); err != nil {
			return err
		}
	} else if err := checkSchema(ctx, writer, cfg.DBConnectTime, "products", "orders", "order_items"); err != nil {
		return err
	}

	killConfig := writerConfig
	killConfig.MaxOpen = 2
	writerKill, err := mysql.Open(ctx, killConfig)
	if err != nil {
		return fmt.Errorf("writer 중단 연결 풀 시작: %w", err)
	}
	defer closePool(writerKill, "writer 중단", &runErr)

	readerKill := writerKill
	if cfg.DBReaderAddr != cfg.DBWriterAddr {
		killConfig.Address = cfg.DBReaderAddr
		readerKill, err = mysql.Open(ctx, killConfig)
		if err != nil {
			return fmt.Errorf("reader 중단 연결 풀 시작: %w", err)
		}
		defer closePool(readerKill, "reader 중단", &runErr)
	}

	store, err := mysql.NewStore(writer, reader, writerKill, readerKill, mysql.Timeouts{
		PoolWait: cfg.DBPoolWait, Transaction: cfg.DBTransaction, Query: cfg.DBQuery,
	})
	if err != nil {
		return err
	}

	listener, err := net.Listen("tcp", cfg.HTTPAddr)
	if err != nil {
		return fmt.Errorf("HTTP 포트 열기: %w", err)
	}
	handler := web.Router(func(ctx context.Context) bool {
		for _, pool := range []*sql.DB{writer, reader} {
			checkCtx, cancel := context.WithTimeout(ctx, cfg.DBPoolWait)
			err := pool.PingContext(checkCtx)
			cancel()
			if err != nil {
				return false
			}
		}
		return true
	}, options)

	cache := redis.New(cfg.RedisAddr, cfg.RedisPassword, cfg.RedisDatabase, cfg.RedisConnect, cfg.RedisCommand,
		cfg.ProductCacheTTL, cfg.OrderKeyTTL, logger)
	defer func() { runErr = errors.Join(runErr, cache.Close()) }()
	members := memberhttp.New(memberhttp.Config{
		URL: cfg.MemberURL, ConnectTimeout: cfg.MemberConnect, ResponseTimeout: cfg.MemberResponse,
		Retries: cfg.MemberRetries, RetryWait: cfg.MemberRetryWait, MaxConcurrent: cfg.MemberMaxCalls,
		CacheTTL: cfg.MemberCacheTTL, CacheSize: cfg.MemberCacheSize,
		Breaker: memberhttp.BreakerConfig{
			Window: cfg.BreakerWindow, Minimum: cfg.BreakerMinimum, Probes: cfg.BreakerProbes,
			Threshold: cfg.BreakerRatio, Slow: cfg.BreakerSlow, OpenFor: cfg.BreakerOpen,
		},
	}, logger)
	defer members.Close()
	notifier := notification.New(cfg.NotificationLimit, members, logger)
	web.Routes(handler, appproduct.New(store, store, cache), apporder.New(store, store, members, cache, cache, notifier), options)
	web.OpenAPIRoute(handler)
	server := &http.Server{Handler: handler}
	logger.Info("상품·주문 서비스를 시작했습니다")
	serverErr := serve(ctx, server, listener, cfg.ShutdownTime)
	drainCtx, cancel := context.WithTimeout(context.Background(), cfg.NotificationShutdown)
	defer cancel()
	return errors.Join(serverErr, notifier.Shutdown(drainCtx))
}

func checkSchema(ctx context.Context, db *sql.DB, limit time.Duration, tables ...string) error {
	ctx, cancel := context.WithTimeout(ctx, limit)
	defer cancel()
	for _, table := range tables {
		rows, err := db.QueryContext(ctx, "SELECT 1 FROM "+table+" LIMIT 0")
		if err != nil {
			return fmt.Errorf("공용 스키마 %s 확인: %w", table, err)
		}
		if err := rows.Close(); err != nil {
			return fmt.Errorf("공용 스키마 %s 확인 쿼리 종료: %w", table, err)
		}
	}
	return nil
}

func migrate(ctx context.Context, cfg mysql.PoolConfig) (runErr error) {
	cfg.IOTimeout = 0
	cfg.MaxOpen = 1
	writer, err := mysql.Open(ctx, cfg)
	if err != nil {
		return fmt.Errorf("마이그레이션 writer 시작: %w", err)
	}
	defer closePool(writer, "마이그레이션 writer", &runErr)

	provider, err := goose.NewProvider(goose.DialectMySQL, writer, migrations.Files)
	if err != nil {
		return fmt.Errorf("마이그레이션 준비: %w", err)
	}
	if _, err := provider.Up(ctx); err != nil {
		return fmt.Errorf("마이그레이션 적용: %w", err)
	}
	return nil
}

func closePool(pool *sql.DB, name string, runErr *error) {
	if err := pool.Close(); err != nil {
		*runErr = errors.Join(*runErr, fmt.Errorf("%s 연결 풀 닫기: %w", name, err))
	}
}

func serve(ctx context.Context, server *http.Server, listener net.Listener, timeout time.Duration) error {
	result := make(chan error, 1)
	go func() {
		result <- server.Serve(listener)
	}()

	select {
	case err := <-result:
		return err
	case <-ctx.Done():
	}
	shutdownCtx, cancel := context.WithTimeout(context.Background(), timeout)
	defer cancel()
	if err := server.Shutdown(shutdownCtx); err != nil {
		return errors.Join(err, server.Close())
	}
	if err := <-result; !errors.Is(err, http.ErrServerClosed) {
		return err
	}
	return nil
}
