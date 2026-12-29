package main

import (
	"context"
	"database/sql"
	"io"
	"net"
	"net/http"
	"net/netip"
	"os"
	"os/signal"
	"syscall"
	"testing"
	"time"

	driver "github.com/go-sql-driver/mysql"
	dockercontainer "github.com/moby/moby/api/types/container"
	"github.com/moby/moby/api/types/network"
	dockerclient "github.com/moby/moby/client"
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
	t.Run("개인정보 필드 설정이 비어 있음", func(t *testing.T) {
		t.Setenv("MASKED_FIELDS", "")
		require.ErrorContains(t, run(t.Context()), "MASKED_FIELDS")
	})
	t.Run("writer 연결 실패", func(t *testing.T) {
		t.Setenv("DB_WRITER_ADDR", "127.0.0.1:0")
		require.ErrorContains(t, run(t.Context()), "writer 시작")
	})
}

func TestMySQLStartupAndHealth(t *testing.T) {
	_, mysqlPort, err := net.SplitHostPort(freeTestAddress(t))
	require.NoError(t, err)
	container, err := tcmysql.Run(t.Context(), "mysql:8.4",
		tcmysql.WithDatabase("member"), tcmysql.WithUsername("member"), tcmysql.WithPassword("member"),
		tc.WithCmd("--default-time-zone=+09:00", "--innodb-redo-log-capacity=16777216", "--skip-log-bin"),
		tc.WithHostConfigModifier(func(cfg *dockercontainer.HostConfig) {
			cfg.PortBindings = network.PortMap{
				network.MustParsePort("3306/tcp"): {{HostIP: netip.MustParseAddr("127.0.0.1"), HostPort: mysqlPort}},
			}
		}),
	)
	tc.CleanupContainer(t, container)
	require.NoError(t, err)

	dsn, err := container.ConnectionString(t.Context(), "parseTime=true", "loc=UTC")
	require.NoError(t, err)
	dbCfg, err := driver.ParseDSN(dsn)
	require.NoError(t, err)

	addr := freeTestAddress(t)

	t.Setenv("HTTP_ADDR", addr)
	t.Setenv("DB_WRITER_ADDR", dbCfg.Addr)
	t.Setenv("DB_READER_ADDR", "")
	t.Setenv("DB_WRITER_MAX_OPEN", "2")
	t.Setenv("DB_READER_MAX_OPEN", "2")
	t.Setenv("DB_POOL_WAIT", "1s")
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

	checkMemberAPI(t, db, "http://"+addr, client)
	t.Run("writer와 reader 분리", func(t *testing.T) { checkSeparateReader(t, db, client) })

	t.Run("DB가 응답하지 않아도 요청 종료", func(t *testing.T) {
		docker, err := tc.NewDockerClientWithOpts(t.Context())
		require.NoError(t, err)
		defer func() { require.NoError(t, docker.Close()) }()
		_, err = docker.ContainerPause(t.Context(), container.GetContainerID(), dockerclient.ContainerPauseOptions{})
		require.NoError(t, err)
		defer func() {
			_, err := docker.ContainerUnpause(t.Context(), container.GetContainerID(), dockerclient.ContainerUnpauseOptions{})
			require.NoError(t, err)
		}()
		start := time.Now()
		patientClient := &http.Client{Timeout: 20 * time.Second}
		result := callMember(t, patientClient, http.MethodPost, "http://"+addr+"/api/v1/members",
			"application/json", "", registerBody("934"))
		requireAPIError(t, result, 503, "SERVICE_UNAVAILABLE")
		require.Less(t, time.Since(start), 20*time.Second)
	})

	stopTime := 5 * time.Second
	require.NoError(t, container.Stop(t.Context(), &stopTime))
	mustHealth(t, client, base, http.StatusServiceUnavailable, "DOWN")
	mustHealth(t, client, base+"/liveness", http.StatusOK, "UP")
	mustHealth(t, client, base+"/readiness", http.StatusOK, "UP")

	require.NoError(t, container.Start(t.Context()))
	require.Eventually(t, func() bool {
		resp, err := client.Get(base)
		if err != nil {
			return false
		}
		_ = resp.Body.Close()
		return resp.StatusCode == http.StatusOK
	}, 15*time.Second, 100*time.Millisecond)
	mustHealth(t, client, base, http.StatusOK, "UP")
}

func freeTestAddress(t *testing.T) string {
	t.Helper()
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	require.NoError(t, err)
	addr := listener.Addr().String()
	require.NoError(t, listener.Close())
	return addr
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

func checkSeparateReader(t *testing.T, writer *sql.DB, client *http.Client) {
	t.Helper()
	readerContainer, err := tcmysql.Run(t.Context(), "mysql:8.4",
		tcmysql.WithDatabase("member"), tcmysql.WithUsername("member"), tcmysql.WithPassword("member"),
		tc.WithHostConfigModifier(func(cfg *dockercontainer.HostConfig) {
			cfg.Tmpfs = map[string]string{"/var/lib/mysql": "size=384m"}
		}),
	)
	tc.CleanupContainer(t, readerContainer)
	require.NoError(t, err)
	dsn, err := readerContainer.ConnectionString(t.Context())
	require.NoError(t, err)
	dsnConfig, err := driver.ParseDSN(dsn)
	require.NoError(t, err)

	require.NoError(t, migrate(t.Context(), mysql.PoolConfig{
		Address: dsnConfig.Addr, User: dsnConfig.User, Password: dsnConfig.Passwd, Database: dsnConfig.DBName,
		ConnectTimeout: 3 * time.Second,
	}))
	reader, err := sql.Open("mysql", dsn)
	require.NoError(t, err)
	defer func() { require.NoError(t, reader.Close()) }()

	const savedPhone = "84000000"
	_, err = reader.ExecContext(t.Context(), `INSERT INTO members
		(id, name, phone_number, gender, registered_at, created_at, updated_at)
		VALUES (42, 'reader', ?, 'FEMALE', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))`, savedPhone)
	require.NoError(t, err)

	addr := freeTestAddress(t)
	t.Setenv("HTTP_ADDR", addr)
	t.Setenv("DB_READER_ADDR", dsnConfig.Addr)
	ctx, cancel := context.WithCancel(t.Context())
	done := make(chan error, 1)
	go func() { done <- run(ctx) }()
	t.Cleanup(func() {
		cancel()
		require.NoError(t, <-done)
	})

	base := "http://" + addr
	require.Eventually(t, func() bool {
		resp, err := client.Get(base + "/actuator/health")
		if err != nil {
			return false
		}
		_ = resp.Body.Close()
		return resp.StatusCode == 200
	}, 10*time.Second, 50*time.Millisecond)
	members := base + "/api/v1/members"
	found := callMember(t, client, http.MethodGet, members+"/42", "", "", "")
	require.Equal(t, 200, found.Status, string(found.Body))
	require.Contains(t, string(found.Body), savedPhone)
	login := callMember(t, client, http.MethodPost, members+"/login", "application/json", "",
		`{"phoneNumber":"84000000"}`)
	require.Equal(t, 200, login.Status, string(login.Body))
	created := callMember(t, client, http.MethodPost, members, "application/json", "", registerBody("84000001"))
	require.Equal(t, 201, created.Status, string(created.Body))
	var total int
	require.NoError(t, writer.QueryRowContext(t.Context(), "SELECT COUNT(*) FROM members WHERE phone_number = '84000001'").Scan(&total))
	require.Equal(t, 1, total)
	require.NoError(t, reader.QueryRowContext(t.Context(), "SELECT COUNT(*) FROM members WHERE phone_number = '84000001'").Scan(&total))
	require.Zero(t, total)
}
