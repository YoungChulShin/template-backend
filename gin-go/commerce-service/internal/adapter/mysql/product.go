package mysql

import (
	"context"
	"errors"
	"time"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/fault"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/product"
	"github.com/shopspring/decimal"
	"gorm.io/gorm"
	"gorm.io/gorm/clause"
)

type productRow struct {
	ID            int64
	Name          string
	Price         decimal.Decimal
	StockQuantity int32
	SaleStatus    product.SaleStatus
	EntityStatus  string
	CreatedAt     time.Time `gorm:"autoCreateTime:false"`
	UpdatedAt     time.Time `gorm:"autoUpdateTime:false"`
}

func (productRow) TableName() string { return "products" }

func (p productRow) domain() product.Product {
	return product.Product{ID: p.ID, Name: p.Name, Price: p.Price, StockQuantity: p.StockQuantity, SaleStatus: p.SaleStatus, Deleted: p.EntityStatus == "DELETED"}
}

func (s *Store) Find(ctx context.Context, id int64) (result product.Product, err error) {
	err = s.read(ctx, func(db *gorm.DB) error {
		row, err := findProduct(db.Where("entity_status = ?", "ACTIVE"), id)
		result = row.domain()
		return err
	})
	return
}

func (s *Store) List(ctx context.Context, status product.SaleStatus, after int64, size int) (result product.Slice, err error) {
	err = s.read(ctx, func(db *gorm.DB) error {
		var rows []productRow
		query := db.Where("entity_status = ? AND id > ?", "ACTIVE", after).Order("id").Limit(size + 1)
		if status != "" {
			query = query.Where("sale_status = ?", status)
		}
		if err := query.Find(&rows).Error; err != nil {
			return databaseFailure{"상품 목록 조회", err}
		}
		result.HasNext = len(rows) > size
		result.Content = make([]product.Product, 0, min(size, len(rows)))
		for _, row := range rows[:min(size, len(rows))] {
			result.Content = append(result.Content, row.domain())
		}
		return nil
	})
	return
}

func findProduct(db *gorm.DB, id int64) (productRow, error) {
	var row productRow
	err := db.Where("id = ?", id).Take(&row).Error
	if errors.Is(err, gorm.ErrRecordNotFound) {
		return row, fault.ProductNotFound
	}
	if err != nil {
		return row, databaseFailure{"상품 조회", err}
	}
	return row, nil
}

func (t transaction) Lock(id int64) (product.Product, error) {
	row, err := findProduct(t.db.Clauses(clause.Locking{Strength: "UPDATE"}).Where("entity_status = ?", "ACTIVE"), id)
	return row.domain(), err
}

func (t transaction) LockProducts(ids []int64) (map[int64]product.Product, error) {
	products := make(map[int64]product.Product, len(ids))
	for _, id := range ids {
		row, err := findProduct(t.db.Clauses(clause.Locking{Strength: "UPDATE"}), id)
		if errors.Is(err, fault.ProductNotFound) {
			continue
		}
		if err != nil {
			return nil, err
		}
		products[id] = row.domain()
	}
	return products, nil
}

func (t transaction) Insert(p product.Product) (int64, error) {
	now := auditTime()
	row := productRow{Name: p.Name, Price: p.Price, StockQuantity: p.StockQuantity, SaleStatus: p.SaleStatus,
		EntityStatus: "ACTIVE", CreatedAt: now, UpdatedAt: now}
	if err := t.db.Create(&row).Error; err != nil {
		return 0, databaseFailure{"상품 등록", err}
	}
	return row.ID, nil
}

func (t transaction) UpdateInfo(p product.Product) error {
	return t.updateProduct(p.ID, map[string]any{"name": p.Name, "price": p.Price})
}

func (t transaction) UpdateStatus(p product.Product) error {
	entity := "ACTIVE"
	if p.Deleted {
		entity = "DELETED"
	}
	return t.updateProduct(p.ID, map[string]any{"sale_status": p.SaleStatus, "entity_status": entity})
}

func (t transaction) SaveStock(p product.Product) error {
	return t.updateProduct(p.ID, map[string]any{"stock_quantity": p.StockQuantity})
}

func (t transaction) updateProduct(id int64, columns map[string]any) error {
	columns["updated_at"] = auditTime()
	result := t.db.Model(&productRow{}).Where("id = ?", id).Updates(columns)
	if result.Error != nil {
		return databaseFailure{"상품 변경", result.Error}
	}
	if result.RowsAffected != 1 {
		return fault.ProductNotFound
	}
	return nil
}
