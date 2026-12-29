package mysql

import (
	"context"
	sqldriver "database/sql/driver"
	"errors"
	"io"
	"log/slog"
	"net"
	"syscall"

	driver "github.com/go-sql-driver/mysql"
)

type databaseFailure struct {
	operation string
	cause     error
}

func (e databaseFailure) Error() string { return e.operation }
func (e databaseFailure) Unwrap() error { return e.cause }

func (e databaseFailure) LogValue() slog.Value {
	attributes := []slog.Attr{slog.String("operation", e.operation)}
	var mysqlErr *driver.MySQLError
	var networkErr *net.OpError
	switch {
	case errors.As(e.cause, &mysqlErr):
		attributes = append(attributes, slog.Int("mysql_code", int(mysqlErr.Number)))
	case errors.Is(e.cause, syscall.ECONNREFUSED):
		attributes = append(attributes, slog.String("reason", "연결 거부"))
	case errors.Is(e.cause, context.DeadlineExceeded):
		attributes = append(attributes, slog.String("reason", "제한 시간 초과"))
	case errors.Is(e.cause, io.EOF), errors.Is(e.cause, driver.ErrInvalidConn), errors.Is(e.cause, sqldriver.ErrBadConn):
		attributes = append(attributes, slog.String("reason", "연결 끊김"))
	case errors.As(e.cause, &networkErr):
		attributes = append(attributes, slog.String("network_operation", networkErr.Op))
	}
	return slog.GroupValue(attributes...)
}
