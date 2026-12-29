package main

import (
	"context"
	"database/sql"
	"io"
	"net"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"testing"
	"time"

	driver "github.com/go-sql-driver/mysql"
	"github.com/stretchr/testify/require"
	tc "github.com/testcontainers/testcontainers-go"
	tcmysql "github.com/testcontainers/testcontainers-go/modules/mysql"

	"github.com/YoungChulShin/template-backend/gin-go/member-service/internal/adapter/mysql"
)

func TestStartupFailures(t *testing.T) {
	t.Run("잘못된 제한값", func(t *testing.T) {
		t.Setenv("DB_WRITER_MAX_OPEN", "0")
		require.ErrorContains(t, run(t.Context()), "DB_WRITER_MAX_OPEN")
	})
	t.Run("writer 연결 실패", func(t *testing.T) {
		t.Setenv("DB_WRITER_ADDR", "127.0.0.1:0")
		require.ErrorContains(t, run(t.Context()), "writer 시작")
	})
}

func TestMySQLStartupAndHealth(t *testing.T) {
	container, err := tcmysql.Run(t.Context(), "mysql:8.4",
		tcmysql.WithDatabase("member"), tcmysql.WithUsername("member"), tcmysql.WithPassword("member"))
	tc.CleanupContainer(t, container)
	require.NoError(t, err)

	dsn, err := container.ConnectionString(t.Context())
	require.NoError(t, err)
	dbCfg, err := driver.ParseDSN(dsn)
	require.NoError(t, err)

	listener, err := net.Listen("tcp", "127.0.0.1:0")
	require.NoError(t, err)
	addr := listener.Addr().String()
	require.NoError(t, listener.Close())

	t.Setenv("HTTP_ADDR", addr)
	t.Setenv("DB_WRITER_ADDR", dbCfg.Addr)
	t.Setenv("DB_READER_ADDR", "")
	t.Setenv("DB_NAME", dbCfg.DBName)
	t.Setenv("DB_USER", dbCfg.User)
	t.Setenv("DB_PASSWORD", dbCfg.Passwd)
	t.Run("reader 연결 실패", func(t *testing.T) {
		t.Setenv("DB_READER_ADDR", "127.0.0.1:0")
		require.ErrorContains(t, run(t.Context()), "reader 시작")
	})
	ctx, cancel := context.WithCancel(t.Context())
	done := make(chan error, 1)
	go func() { done <- run(ctx) }()
	t.Cleanup(func() {
		cancel()
		require.NoError(t, <-done)
	})

	client := &http.Client{Timeout: 8 * time.Second}
	base := "http://" + addr + "/actuator/health"
	require.Eventually(t, func() bool {
		resp, err := client.Get(base)
		if err != nil {
			return false
		}
		_ = resp.Body.Close()
		return resp.StatusCode == http.StatusOK
	}, 15*time.Second, 50*time.Millisecond)
	mustHealth(t, client, base, http.StatusOK, "UP")

	db, err := sql.Open("mysql", dsn)
	require.NoError(t, err)
	defer func() { require.NoError(t, db.Close()) }()
	var ddl string
	var table string
	require.NoError(t, db.QueryRowContext(t.Context(), "SHOW CREATE TABLE members").Scan(&table, &ddl))
	require.Equal(t, "members", table)
	for _, definition := range []string{
		"`id` bigint NOT NULL AUTO_INCREMENT",
		"`name` varchar(255) NOT NULL",
		"`phone_number` varchar(255) CHARACTER SET ascii",
		"`gender` varchar(6) CHARACTER SET ascii COLLATE ascii_bin NOT NULL",
		"`registered_at` datetime(6) NOT NULL",
		"`created_at` datetime(6) NOT NULL",
		"`updated_at` datetime(6) NOT NULL",
		"PRIMARY KEY (`id`)",
		"UNIQUE KEY `uk_members_phone_number` (`phone_number`)",
		"CONSTRAINT `ck_members_gender` CHECK",
		"ENGINE=InnoDB",
		"DEFAULT CHARSET=utf8mb4",
	} {
		require.Contains(t, ddl, definition)
	}
	var nullable string
	require.NoError(t, db.QueryRowContext(t.Context(),
		"SELECT IS_NULLABLE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'members' AND COLUMN_NAME = 'phone_number'").Scan(&nullable))
	require.Equal(t, "NO", nullable)

	t.Run("reader가 변경 거부", func(t *testing.T) {
		reader, err := mysql.Open(t.Context(), mysql.PoolConfig{
			Address: dbCfg.Addr, User: dbCfg.User, Password: dbCfg.Passwd, Database: dbCfg.DBName,
			ConnectTimeout: 3 * time.Second, MaxOpen: 1, ReadOnly: true,
		})
		require.NoError(t, err)
		defer func() { require.NoError(t, reader.Close()) }()
		var total int
		require.NoError(t, reader.QueryRowContext(t.Context(), "SELECT COUNT(*) FROM members").Scan(&total))
		_, err = reader.ExecContext(t.Context(), "DELETE FROM members")
		var mysqlErr *driver.MySQLError
		require.ErrorAs(t, err, &mysqlErr)
		require.Equal(t, uint16(1792), mysqlErr.Number)
	})

	var applied int
	require.NoError(t, db.QueryRowContext(t.Context(),
		"SELECT COUNT(*) FROM goose_db_version WHERE version_id = 1 AND is_applied = 1").Scan(&applied))
	require.Equal(t, 1, applied)

	stopTime := 5 * time.Second
	require.NoError(t, container.Stop(t.Context(), &stopTime))
	mustHealth(t, client, base, http.StatusServiceUnavailable, "DOWN")
	mustHealth(t, client, base+"/liveness", http.StatusOK, "UP")
	mustHealth(t, client, base+"/readiness", http.StatusOK, "UP")
}

func mustHealth(t *testing.T, client *http.Client, url string, code int, status string) {
	t.Helper()
	response, err := client.Get(url)
	require.NoError(t, err)
	defer func() { _ = response.Body.Close() }()
	body, err := io.ReadAll(response.Body)
	require.NoError(t, err)
	require.Equal(t, code, response.StatusCode)
	require.JSONEq(t, `{"status":"`+status+`"}`, string(body))
}

func TestSIGTERMDrainsActiveRequest(t *testing.T) {
	ctx, stop := signal.NotifyContext(t.Context(), syscall.SIGTERM)
	defer stop()

	listener, err := net.Listen("tcp", "127.0.0.1:0")
	require.NoError(t, err)
	defer func() { _ = listener.Close() }()

	entered := make(chan struct{}, 1)
	release := make(chan struct{})
	handler := http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path == "/held" {
			entered <- struct{}{}
			select {
			case <-release:
			case <-r.Context().Done():
				return
			}
		}
		w.WriteHeader(http.StatusOK)
	})
	done := make(chan error, 1)
	go func() {
		done <- serve(ctx, &http.Server{Handler: handler}, listener, 5*time.Second)
	}()

	client := &http.Client{Timeout: 6 * time.Second}
	base := "http://" + listener.Addr().String()
	response := make(chan struct {
		status int
		err    error
	}, 1)
	go func() {
		resp, err := client.Get(base + "/held")
		outcome := struct {
			status int
			err    error
		}{err: err}
		if resp != nil {
			outcome.status = resp.StatusCode
			_ = resp.Body.Close()
		}
		response <- outcome
	}()
	select {
	case <-entered:
	case <-time.After(3 * time.Second):
		t.Fatal("요청이 핸들러에 들어오지 않았습니다")
	}

	process, err := os.FindProcess(os.Getpid())
	require.NoError(t, err)
	require.NoError(t, process.Signal(syscall.SIGTERM))
	require.Eventually(t, func() bool {
		resp, err := client.Get(base + "/new")
		if resp != nil {
			_ = resp.Body.Close()
		}
		return err != nil
	}, 2*time.Second, 20*time.Millisecond)

	close(release)
	result := <-response
	require.NoError(t, result.err)
	require.Equal(t, http.StatusOK, result.status)
	require.NoError(t, <-done)
}
