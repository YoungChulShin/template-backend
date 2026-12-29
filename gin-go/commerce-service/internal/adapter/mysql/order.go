package mysql

import (
	"context"
	"database/sql"
	"errors"
	"time"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/fault"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/order"
	"github.com/shopspring/decimal"
	"gorm.io/gorm"
)

type orderRow struct {
	ID        int64
	MemberID  int64
	Status    order.Status
	OrderedAt time.Time
	Version   int64
	CreatedAt time.Time `gorm:"autoCreateTime:false"`
	UpdatedAt time.Time `gorm:"autoUpdateTime:false"`
	Items     []itemRow `gorm:"foreignKey:OrderID"`
}

func (orderRow) TableName() string { return "orders" }

type itemRow struct {
	ID          int64
	OrderID     int64
	ProductID   int64
	ProductName string
	OrderPrice  decimal.Decimal
	Quantity    int32
}

func (itemRow) TableName() string { return "order_items" }

func (t transaction) InsertOrder(o order.Order) (int64, error) {
	now := auditTime()
	row := orderRow{MemberID: o.MemberID, Status: o.Status, OrderedAt: o.OrderedAt, CreatedAt: now, UpdatedAt: now}
	if err := t.db.Omit("Items").Create(&row).Error; err != nil {
		return 0, databaseFailure{"주문 저장", err}
	}
	items := make([]itemRow, 0, len(o.Items))
	for _, item := range o.Items {
		items = append(items, itemRow{OrderID: row.ID, ProductID: item.ProductID, ProductName: item.ProductName, OrderPrice: item.OrderPrice, Quantity: item.Quantity})
	}
	if err := t.db.Create(&items).Error; err != nil {
		return 0, databaseFailure{"주문항목 저장", err}
	}
	return row.ID, nil
}

func (t transaction) UpdateOrder(o order.Order) error {
	result := t.db.Model(&orderRow{}).Where("id = ? AND version = ?", o.ID, o.Version).Updates(map[string]any{
		"status": o.Status, "version": gorm.Expr("version + 1"), "updated_at": auditTime(),
	})
	if result.Error != nil {
		return databaseFailure{"주문 상태 변경", result.Error}
	}
	if result.RowsAffected != 1 {
		return fault.OrderConcurrentModification
	}
	return nil
}

func (t transaction) GetOrder(id, memberID int64) (order.Order, error) {
	return readOrder(t.db, id, memberID)
}

func (s *Store) FindOrder(ctx context.Context, id, memberID int64) (result order.Order, err error) {
	err = s.read(ctx, func(db *gorm.DB) error {
		result, err = readOrder(db, id, memberID)
		return err
	})
	return
}

func readOrder(db *gorm.DB, id, memberID int64) (order.Order, error) {
	query := db.Where("id = ?", id)
	if memberID != 0 {
		query = query.Where("member_id = ?", memberID)
	}
	var row orderRow
	err := query.Preload("Items", func(db *gorm.DB) *gorm.DB { return db.Order("id ASC") }).Take(&row).Error
	if errors.Is(err, gorm.ErrRecordNotFound) {
		return order.Order{}, fault.OrderNotFound
	}
	if err != nil {
		return order.Order{}, databaseFailure{"주문 상세 조회", err}
	}
	o := order.Order{ID: row.ID, MemberID: row.MemberID, Status: row.Status, OrderedAt: row.OrderedAt, Version: row.Version, Items: make([]order.Item, 0, len(row.Items))}
	for _, item := range row.Items {
		value := order.Item{ProductID: item.ProductID, ProductName: item.ProductName, OrderPrice: item.OrderPrice, Quantity: item.Quantity}
		o.Items = append(o.Items, value)
		o.Total = o.Total.Add(value.Amount())
	}
	return o, nil
}

type summaryRow struct {
	ID        int64
	MemberID  int64
	Status    order.Status
	OrderedAt time.Time
	Total     decimal.Decimal
}

func summaries(db *gorm.DB, query *gorm.DB) ([]order.Order, error) {
	var rows []summaryRow
	err := db.Table("(?) AS listed", query).
		Select("listed.*, COALESCE((SELECT SUM(i.order_price * i.quantity) FROM order_items i WHERE i.order_id = listed.id), 0) AS total").
		Order("listed.id DESC").Scan(&rows).Error
	if err != nil {
		return nil, databaseFailure{"주문 목록 조회", err}
	}
	result := make([]order.Order, 0, len(rows))
	for _, row := range rows {
		result = append(result, order.Order{ID: row.ID, MemberID: row.MemberID, Status: row.Status, OrderedAt: row.OrderedAt, Total: row.Total})
	}
	return result, nil
}

func ordersQuery(db *gorm.DB, memberID int64, status order.Status) *gorm.DB {
	query := db.Table("orders")
	if memberID != 0 {
		query = query.Where("member_id = ?", memberID)
	}
	if status != "" {
		query = query.Where("status = ?", status)
	}
	return query
}

func (s *Store) ListOrders(ctx context.Context, memberID int64, status order.Status, page, size int) (result order.Page, err error) {
	err = s.read(ctx, func(db *gorm.DB) error {
		// 같은 읽기 시점의 전체 개수와 페이지를 반환한다.
		return db.Transaction(func(tx *gorm.DB) error {
			if err := ordersQuery(tx, memberID, status).Count(&result.Total).Error; err != nil {
				return databaseFailure{"주문 개수 조회", err}
			}
			query := ordersQuery(tx, memberID, status).Select("id, member_id, status, ordered_at").Order("id DESC").Offset(page * size).Limit(size)
			result.Content, err = summaries(tx, query)
			return err
		}, &sql.TxOptions{ReadOnly: true})
	})
	return
}

func (s *Store) ListAllOrders(ctx context.Context, status order.Status, before int64, size int) (result order.Slice, err error) {
	err = s.read(ctx, func(db *gorm.DB) error {
		query := ordersQuery(db, 0, status).Select("id, member_id, status, ordered_at").Order("id DESC").Limit(size + 1)
		if before != 0 {
			query = query.Where("id < ?", before)
		}
		values, err := summaries(db, query)
		result.HasNext = len(values) > size
		result.Content = values[:min(len(values), size)]
		return err
	})
	return
}
