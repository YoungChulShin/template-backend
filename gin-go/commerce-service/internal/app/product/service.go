package product

import (
	"context"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/product"
	"github.com/shopspring/decimal"
)

type Service struct {
	reader Catalog
	tx     Transaction
	cache  DetailCache
}

func New(reader Catalog, tx Transaction, cache DetailCache) *Service {
	return &Service{reader, tx, cache}
}

func (s *Service) Find(ctx context.Context, id int64) (product.Product, error) {
	if found, ok := s.cache.Get(ctx, id); ok {
		return found, nil
	}
	found, err := s.reader.Find(ctx, id)
	if err == nil {
		s.cache.Put(ctx, found)
	}
	return found, err
}

func (s *Service) List(ctx context.Context, status product.SaleStatus, after int64, size int) (product.Slice, error) {
	return s.reader.List(ctx, status, after, size)
}

func (s *Service) Register(ctx context.Context, name string, price decimal.Decimal, quantity int32) (int64, error) {
	ctx = context.WithoutCancel(ctx)
	var id int64
	err := s.tx.WriteProducts(ctx, func(store CatalogWriter) error {
		var err error
		id, err = store.Insert(product.Product{Name: name, Price: price, StockQuantity: quantity, SaleStatus: product.OnSale})
		return err
	})
	return id, err
}

func (s *Service) Update(ctx context.Context, id int64, name string, price decimal.Decimal) (product.Product, error) {
	var result product.Product
	err := s.change(ctx, id, func(store CatalogWriter, current product.Product) error {
		result = current
		result.Name, result.Price = name, price
		if current.Name == name && current.Price.Equal(price) {
			return nil
		}
		return store.UpdateInfo(result)
	})
	return result, err
}

func (s *Service) Status(ctx context.Context, id int64, status product.SaleStatus) error {
	return s.change(ctx, id, func(store CatalogWriter, current product.Product) error {
		if current.SaleStatus == status {
			return nil
		}
		current.SaleStatus = status
		return store.UpdateStatus(current)
	})
}

func (s *Service) Delete(ctx context.Context, id int64) error {
	return s.change(ctx, id, func(store CatalogWriter, current product.Product) error {
		current.Deleted = true
		return store.UpdateStatus(current)
	})
}

func (s *Service) change(ctx context.Context, id int64, change func(CatalogWriter, product.Product) error) error {
	ctx = context.WithoutCancel(ctx)
	err := s.tx.WriteProducts(ctx, func(store CatalogWriter) error {
		current, err := store.Lock(id)
		if err != nil {
			return err
		}
		return change(store, current)
	})
	if err == nil {
		s.cache.Invalidate(ctx, id)
	}
	return err
}
