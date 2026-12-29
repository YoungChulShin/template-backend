package mysql

import (
	"context"
	"database/sql"
	"fmt"
	"time"

	driver "github.com/go-sql-driver/mysql"
)

type PoolConfig struct {
	Address        string
	User           string
	Password       string
	Database       string
	ConnectTimeout time.Duration
	MaxOpen        int
	ReadOnly       bool
}

func Open(ctx context.Context, cfg PoolConfig) (*sql.DB, error) {
	dsn := driver.NewConfig()
	dsn.Net = "tcp"
	dsn.Addr = cfg.Address
	dsn.User = cfg.User
	dsn.Passwd = cfg.Password
	dsn.DBName = cfg.Database
	dsn.Timeout = cfg.ConnectTimeout
	dsn.ParseTime = true
	dsn.Loc = time.UTC
	if cfg.ReadOnly {
		dsn.Params = map[string]string{"transaction_read_only": "1"}
	}

	connector, err := driver.NewConnector(dsn)
	if err != nil {
		return nil, fmt.Errorf("MySQL 연결 설정: %w", err)
	}
	pool := sql.OpenDB(connector)
	pool.SetMaxOpenConns(cfg.MaxOpen)
	pool.SetMaxIdleConns(cfg.MaxOpen)

	ctx, cancel := context.WithTimeout(ctx, cfg.ConnectTimeout)
	defer cancel()
	if err := pool.PingContext(ctx); err != nil {
		_ = pool.Close()
		return nil, fmt.Errorf("MySQL 연결 확인: %w", err)
	}
	return pool, nil
}
