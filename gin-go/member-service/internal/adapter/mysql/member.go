package mysql

import (
	"context"
	"database/sql"
	"errors"
	"fmt"
	"time"

	app "github.com/YoungChulShin/template-backend/gin-go/member-service/internal/app/member"
	"github.com/YoungChulShin/template-backend/gin-go/member-service/internal/domain/member"
	driver "github.com/go-sql-driver/mysql"
	gormmysql "gorm.io/driver/mysql"
	"gorm.io/gorm"
	"gorm.io/gorm/logger"
)

type Timeouts struct {
	PoolWait    time.Duration
	Transaction time.Duration
	Query       time.Duration
}

type Members struct {
	db         *gorm.DB
	writer     *sql.DB
	reader     *sql.DB
	writerKill *sql.DB
	readerKill *sql.DB
	timeouts   Timeouts
}

func NewMembers(writer, reader, writerKill, readerKill *sql.DB, limits Timeouts) (*Members, error) {
	db, err := gorm.Open(gormmysql.New(gormmysql.Config{
		Conn: writer, SkipInitializeWithVersion: true,
	}), &gorm.Config{
		DisableAutomaticPing: true, SkipDefaultTransaction: true,
		Logger: logger.Default.LogMode(logger.Silent),
	})
	if err != nil {
		return nil, fmt.Errorf("GORM 연결 설정: %w", err)
	}
	return &Members{
		db: db, writer: writer, reader: reader, writerKill: writerKill, readerKill: readerKill, timeouts: limits,
	}, nil
}

type memberRow struct {
	ID           int64
	Name         string
	PhoneNumber  string
	Gender       string
	RegisteredAt time.Time
	CreatedAt    time.Time `gorm:"autoCreateTime:false"`
	UpdatedAt    time.Time `gorm:"autoUpdateTime:false"`
}

func (memberRow) TableName() string { return "members" }

type memberWriter struct{ db *gorm.DB }

func (w memberWriter) Insert(m member.Member) (int64, error) {
	row := memberRow{
		Name: m.Name, PhoneNumber: string(m.PhoneNumber), Gender: string(m.Gender),
		RegisteredAt: m.RegisteredAt, CreatedAt: m.RegisteredAt, UpdatedAt: m.RegisteredAt,
	}
	if err := w.db.Create(&row).Error; err != nil {
		var mysqlErr *driver.MySQLError
		if errors.As(err, &mysqlErr) && mysqlErr.Number == 1062 {
			return 0, member.ErrDuplicatePhoneNumber
		}
		return 0, databaseFailure{"회원 저장", err}
	}
	return row.ID, nil
}

func (m *Members) Write(ctx context.Context, work func(app.Stores) error) error {
	return m.withConnection(ctx, m.writer, m.writerKill, m.timeouts.Transaction, true,
		func(ctx context.Context, conn *sql.Conn) error {
			tx, err := conn.BeginTx(ctx, nil)
			if err != nil {
				return databaseFailure{"회원 트랜잭션 시작", err}
			}
			defer func() { _ = tx.Rollback() }()
			if err := work(app.Stores{Members: memberWriter{db: m.session(ctx, tx)}}); err != nil {
				return err
			}
			if err := tx.Commit(); err != nil {
				return databaseFailure{"회원 트랜잭션 커밋", err}
			}
			return nil
		})
}

func (m *Members) FindByID(ctx context.Context, id int64) (member.Member, error) {
	return m.find(ctx, "id = ?", id)
}

func (m *Members) FindByPhoneNumber(ctx context.Context, phone member.PhoneNumber) (member.Member, error) {
	return m.find(ctx, "phone_number = ?", phone)
}

func (m *Members) find(ctx context.Context, condition string, value any) (member.Member, error) {
	var row memberRow
	err := m.withConnection(ctx, m.reader, m.readerKill, m.timeouts.Query, false,
		func(ctx context.Context, conn *sql.Conn) error {
			err := m.session(ctx, conn).Where(condition, value).Take(&row).Error
			if errors.Is(err, gorm.ErrRecordNotFound) {
				return member.ErrMemberNotFound
			}
			if err != nil {
				return databaseFailure{"회원 읽기", err}
			}
			return nil
		})
	if err != nil {
		return member.Member{}, err
	}
	return member.Member{
		ID: row.ID, Name: row.Name, PhoneNumber: member.PhoneNumber(row.PhoneNumber),
		Gender: member.Gender(row.Gender), RegisteredAt: row.RegisteredAt,
	}, nil
}

func (m *Members) session(ctx context.Context, conn gorm.ConnPool) *gorm.DB {
	db := m.db.Session(&gorm.Session{NewDB: true, Context: ctx})
	db.Statement.ConnPool = conn
	return db
}
