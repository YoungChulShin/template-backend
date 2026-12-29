package mysql

import (
	"context"
	"database/sql"
	sqldriver "database/sql/driver"
	"errors"
	"fmt"
	"io"
	"net"
	"time"

	app "github.com/YoungChulShin/template-backend/gin-go/member-service/internal/app/member"
	driver "github.com/go-sql-driver/mysql"
)

func (m *Members) withConnection(
	ctx context.Context, pool, killPool *sql.DB, limit time.Duration, includeWait bool,
	work func(context.Context, *sql.Conn) error,
) (opErr error) {
	start := time.Now()
	waitCtx, cancelWait := context.WithTimeout(ctx, m.timeouts.PoolWait)
	conn, err := pool.Conn(waitCtx)
	cancelWait()
	if err != nil {
		return fmt.Errorf("%w: %w", app.ErrUnavailable, databaseFailure{"연결 확보", err})
	}
	defer func() { _ = conn.Close() }()

	deadline := time.Now().Add(limit)
	if includeWait {
		deadline = start.Add(limit)
	}
	opCtx, cancel := context.WithDeadline(ctx, deadline)
	defer cancel()

	var id uint64
	if err := conn.QueryRowContext(opCtx, "SELECT CONNECTION_ID()").Scan(&id); err != nil {
		return dbError(databaseFailure{"연결 번호 조회", err})
	}

	killDeadline := start.Add(max(m.timeouts.Transaction, m.timeouts.Query) + m.timeouts.PoolWait)
	stopQuery := func() error {
		return stopConnection(context.WithoutCancel(ctx), killPool, id, killDeadline)
	}
	stopped := make(chan error, 1)
	stop := context.AfterFunc(opCtx, func() {
		stopped <- stopQuery()
	})
	defer func() {
		var killErr error
		if stop() {
			if opCtx.Err() == nil {
				return
			}
			killErr = stopQuery()
		} else {
			killErr = <-stopped
		}
		// 풀에 반환하기 전에 연결을 폐기해 다음 요청을 끊지 않도록 한다.
		_ = conn.Raw(func(any) error { return sqldriver.ErrBadConn })
		opErr = fmt.Errorf("%w: 쿼리 제한: %w", app.ErrUnavailable, errors.Join(killErr, opCtx.Err(), opErr))
	}()
	return dbError(work(opCtx, conn))
}

func stopConnection(ctx context.Context, pool *sql.DB, id uint64, deadline time.Time) error {
	ctx, cancel := context.WithDeadline(ctx, deadline)
	defer cancel()

	if _, err := pool.ExecContext(ctx, fmt.Sprintf("KILL CONNECTION %d", id)); err != nil {
		var mysqlErr *driver.MySQLError
		if errors.As(err, &mysqlErr) && mysqlErr.Number == 1094 {
			return nil
		}
		return databaseFailure{"MySQL 연결 중단", err}
	}

	ticker := time.NewTicker(10 * time.Millisecond)
	defer ticker.Stop()
	for {
		var exists bool
		err := pool.QueryRowContext(ctx,
			"SELECT EXISTS(SELECT 1 FROM information_schema.PROCESSLIST WHERE ID = ?)", id).Scan(&exists)
		if err != nil {
			return databaseFailure{"MySQL 연결 중단 확인", err}
		}
		if !exists {
			return nil
		}
		select {
		case <-ctx.Done():
			return databaseFailure{"MySQL 연결 중단 확인", ctx.Err()}
		case <-ticker.C:
		}
	}
}

func dbError(err error) error {
	if err == nil {
		return nil
	}
	var netErr net.Error
	if errors.As(err, &netErr) || errors.Is(err, context.DeadlineExceeded) ||
		errors.Is(err, context.Canceled) || errors.Is(err, driver.ErrInvalidConn) ||
		errors.Is(err, sqldriver.ErrBadConn) || errors.Is(err, sql.ErrConnDone) || errors.Is(err, io.EOF) {
		return fmt.Errorf("%w: %w", app.ErrUnavailable, err)
	}
	var mysqlErr *driver.MySQLError
	if errors.As(err, &mysqlErr) {
		switch mysqlErr.Number {
		case 1040, 1053, 1205, 1213, 1317:
			return fmt.Errorf("%w: %w", app.ErrUnavailable, err)
		}
	}
	return err
}
