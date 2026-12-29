package order

import (
	"context"
	"errors"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/order"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/product"
)

var ErrCommitUnknown = errors.New("주문 커밋 결과를 확인할 수 없습니다")

type History interface {
	FindOrder(context.Context, int64, int64) (order.Order, error)
	ListOrders(context.Context, int64, order.Status, int, int) (order.Page, error)
	ListAllOrders(context.Context, order.Status, int64, int) (order.Slice, error)
}

type OrderWriter interface {
	LockProducts([]int64) (map[int64]product.Product, error)
	SaveStock(product.Product) error
	InsertOrder(order.Order) (int64, error)
	GetOrder(int64, int64) (order.Order, error)
	UpdateOrder(order.Order) error
}

type Transaction interface {
	WriteOrders(context.Context, func(OrderWriter) error) error
}

type MemberLookup interface {
	FindMember(context.Context, int64) (order.Member, error)
}

type OrderRequests interface {
	Reserve(context.Context, int64, string) (string, error)
	Release(context.Context, int64, string, string)
}

type ProductInvalidator interface {
	Invalidate(context.Context, ...int64)
}

type OrderNotifier interface {
	Submit(context.Context, order.Notification)
}
