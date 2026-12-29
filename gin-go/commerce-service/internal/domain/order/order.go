package order

import (
	"time"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/fault"
	"github.com/shopspring/decimal"
)

type Status string

const (
	Ordered   Status = "ORDERED"
	Shipping  Status = "SHIPPING"
	Delivered Status = "DELIVERED"
	Canceled  Status = "CANCELED"
)

type ItemRequest struct {
	ProductID int64
	Quantity  int32
}

type Item struct {
	ProductID   int64
	ProductName string
	OrderPrice  decimal.Decimal
	Quantity    int32
}

func (i Item) Amount() decimal.Decimal {
	return i.OrderPrice.Mul(decimal.NewFromInt(int64(i.Quantity)))
}

type Order struct {
	ID        int64
	MemberID  int64
	Status    Status
	OrderedAt time.Time
	Version   int64
	Items     []Item
	Total     decimal.Decimal
}

type Page struct {
	Content []Order
	Total   int64
}

type Slice struct {
	Content []Order
	HasNext bool
}

func (o *Order) ChangeStatus(next Status) error {
	if (o.Status == Ordered && (next == Canceled || next == Shipping)) ||
		(o.Status == Shipping && next == Delivered) {
		o.Status = next
		return nil
	}
	return fault.OrderStatusNotAllowed
}

type Member struct {
	ID          int64
	PhoneNumber string
}

type Notification struct {
	OrderID  int64
	MemberID int64
	Status   Status
}
