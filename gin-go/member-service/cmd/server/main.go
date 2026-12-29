package main

import (
	"context"
	"database/sql"
	"errors"
	"fmt"
	"log"
	"net"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"

	"github.com/pressly/goose/v3"

	"github.com/YoungChulShin/template-backend/gin-go/member-service/db/migrations"
	"github.com/YoungChulShin/template-backend/gin-go/member-service/internal/adapter/mysql"
	"github.com/YoungChulShin/template-backend/gin-go/member-service/internal/adapter/web"
	"github.com/YoungChulShin/template-backend/gin-go/member-service/internal/platform/config"
)

func main() {
	ctx, stop := signal.NotifyContext(context.Background(), syscall.SIGTERM, os.Interrupt)
	defer stop()
	if err := run(ctx); err != nil {
		log.Print(err)
		os.Exit(1)
	}
}

func run(ctx context.Context) (runErr error) {
	cfg, err := config.Load()
	if err != nil {
		return err
	}

	dbCfg := mysql.PoolConfig{
		Address: cfg.DBWriterAddr, User: cfg.DBUser, Password: cfg.DBPassword,
		Database: cfg.DBName, ConnectTimeout: cfg.DBConnectTime, MaxOpen: cfg.DBWriterMaxOpen,
	}
	writer, err := mysql.Open(ctx, dbCfg)
	if err != nil {
		return fmt.Errorf("writer 시작: %w", err)
	}
	defer func() {
		if err := writer.Close(); err != nil {
			runErr = errors.Join(runErr, fmt.Errorf("writer 연결 풀 닫기: %w", err))
		}
	}()

	dbCfg.Address = cfg.DBReaderAddr
	dbCfg.MaxOpen = cfg.DBReaderMaxOpen
	dbCfg.ReadOnly = true
	reader, err := mysql.Open(ctx, dbCfg)
	if err != nil {
		return fmt.Errorf("reader 시작: %w", err)
	}
	defer func() {
		if err := reader.Close(); err != nil {
			runErr = errors.Join(runErr, fmt.Errorf("reader 연결 풀 닫기: %w", err))
		}
	}()

	provider, err := goose.NewProvider(goose.DialectMySQL, writer, migrations.Files)
	if err != nil {
		return fmt.Errorf("마이그레이션 준비: %w", err)
	}
	if _, err := provider.Up(ctx); err != nil {
		return fmt.Errorf("마이그레이션 적용: %w", err)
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
	})
	server := &http.Server{Handler: handler}
	return serve(ctx, server, listener, cfg.ShutdownTime)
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
