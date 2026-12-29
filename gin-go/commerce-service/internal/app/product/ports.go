package product

import (
	"context"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/product"
)

type Catalog interface {
	Find(context.Context, int64) (product.Product, error)
	List(context.Context, product.SaleStatus, int64, int) (product.Slice, error)
}

type CatalogWriter interface {
	Lock(int64) (product.Product, error)
	Insert(product.Product) (int64, error)
	UpdateInfo(product.Product) error
	UpdateStatus(product.Product) error
}

type Transaction interface {
	WriteProducts(context.Context, func(CatalogWriter) error) error
}

type DetailCache interface {
	Get(context.Context, int64) (product.Product, bool)
	Put(context.Context, product.Product)
	Invalidate(context.Context, ...int64)
}
