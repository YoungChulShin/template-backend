package mysql

import (
	"context"
	"database/sql"
	"errors"
	"fmt"
	"time"

	apporder "github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/app/order"
	appproduct "github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/app/product"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/fault"
	gormmysql "gorm.io/driver/mysql"
	"gorm.io/gorm"
	"gorm.io/gorm/logger"
)

type Timeouts struct {
	PoolWait    time.Duration
	Transaction time.Duration
	Query       time.Duration
}

type Store struct {
	db                                     *gorm.DB
	writer, reader, writerKill, readerKill *sql.DB
	timeouts                               Timeouts
}

func NewStore(writer, reader, writerKill, readerKill *sql.DB, limits Timeouts) (*Store, error) {
	db, err := gorm.Open(gormmysql.New(gormmysql.Config{Conn: writer, SkipInitializeWithVersion: true}),
		&gorm.Config{DisableAutomaticPing: true, SkipDefaultTransaction: true, Logger: logger.Default.LogMode(logger.Silent)})
	if err != nil {
		return nil, fmt.Errorf("GORM 연결 설정: %w", err)
	}
	return &Store{db, writer, reader, writerKill, readerKill, limits}, nil
}

func (s *Store) session(ctx context.Context, conn gorm.ConnPool) *gorm.DB {
	db := s.db.Session(&gorm.Session{NewDB: true, Context: ctx})
	db.Statement.ConnPool = conn
	return db
}

func (s *Store) read(ctx context.Context, work func(*gorm.DB) error) error {
	return s.withConnection(ctx, s.reader, s.readerKill, s.timeouts.Query, false, func(ctx context.Context, conn *sql.Conn) error {
		return work(s.session(ctx, conn))
	})
}

func (s *Store) WriteProducts(ctx context.Context, work func(appproduct.CatalogWriter) error) error {
	return s.write(ctx, func(t transaction) error { return work(t) })
}

func (s *Store) WriteOrders(ctx context.Context, work func(apporder.OrderWriter) error) error {
	return s.write(ctx, func(t transaction) error { return work(t) })
}

func (s *Store) write(ctx context.Context, work func(transaction) error) error {
	var commitAttempted bool
	err := s.withConnection(ctx, s.writer, s.writerKill, s.timeouts.Transaction, true, func(ctx context.Context, conn *sql.Conn) error {
		tx, err := conn.BeginTx(ctx, nil)
		if err != nil {
			return databaseFailure{"트랜잭션 시작", err}
		}
		defer func() { _ = tx.Rollback() }()
		if err := work(transaction{db: s.session(ctx, tx)}); err != nil {
			return err
		}
		if ctx.Err() != nil {
			return ctx.Err()
		}
		commitAttempted = true
		if err := tx.Commit(); err != nil {
			if errors.Is(err, sql.ErrTxDone) || errors.Is(err, context.DeadlineExceeded) || errors.Is(err, context.Canceled) {
				commitAttempted = false
			}
			return fmt.Errorf("%w: %w", fault.Unavailable, databaseFailure{"트랜잭션 커밋", err})
		}
		return nil
	})
	if err != nil && commitAttempted {
		return errors.Join(err, apporder.ErrCommitUnknown)
	}
	return err
}

type transaction struct{ db *gorm.DB }

func auditTime() time.Time { return time.Now().UTC().Truncate(time.Microsecond) }
