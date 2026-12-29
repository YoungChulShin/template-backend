package web

import (
	"encoding/json"
	"regexp"
	"strconv"
	"time"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/order"
	"github.com/gin-gonic/gin"
)

type orderItemRequest struct {
	ProductID *int64 `json:"productId" validate:"required,gt=0"`
	Quantity  *int32 `json:"quantity" validate:"required,gt=0"`
}

type placeOrder struct {
	Items []*orderItemRequest `json:"items" validate:"required,min=1,max=100,dive,required"`
}

type orderView struct {
	OrderID     int64           `json:"orderId"`
	MemberID    int64           `json:"memberId,omitempty"`
	Status      order.Status    `json:"status"`
	TotalAmount json.RawMessage `json:"totalAmount"`
	OrderedAt   time.Time       `json:"orderedAt"`
}

type itemView struct {
	ProductID   int64           `json:"productId"`
	ProductName string          `json:"productName"`
	OrderPrice  json.RawMessage `json:"orderPrice"`
	Quantity    int32           `json:"quantity"`
	ItemAmount  json.RawMessage `json:"itemAmount"`
}

type orderDetailView struct {
	orderView
	Items []itemView `json:"items"`
}

func orderResponse(o order.Order, member bool) orderView {
	view := orderView{OrderID: o.ID, Status: o.Status, TotalAmount: json.RawMessage(o.Total.String()), OrderedAt: o.OrderedAt}
	if member {
		view.MemberID = o.MemberID
	}
	return view
}

var requestKeyPattern = regexp.MustCompile("^[A-Za-z0-9_-]{1,64}$")

func (r routes) orderPlace(c *gin.Context) {
	var input placeOrder
	if !r.read(c, &input) {
		return
	}
	memberID, ok := positive(c.GetHeader("User-Id"))
	key := c.GetHeader("Idempotency-Key")
	if !ok || !requestKeyPattern.MatchString(key) {
		invalidRequest(c)
		return
	}
	items := make([]order.ItemRequest, 0, len(input.Items))
	for _, item := range input.Items {
		items = append(items, order.ItemRequest{ProductID: *item.ProductID, Quantity: *item.Quantity})
	}
	id, err := r.orders.Place(c.Request.Context(), memberID, key, items)
	r.respond(c, 201, gin.H{"orderId": id}, err)
}

func (r routes) orderDetail(c *gin.Context)      { r.findOrder(c, true) }
func (r routes) orderAdminDetail(c *gin.Context) { r.findOrder(c, false) }

func (r routes) findOrder(c *gin.Context, owned bool) {
	logRequest(c, nil)
	id, ok := positive(c.Param("orderId"))
	memberID, memberOK := requestMember(c, owned)
	if !ok || !memberOK {
		invalidRequest(c)
		return
	}
	value, err := r.orders.Find(c.Request.Context(), id, memberID)
	items := make([]itemView, 0, len(value.Items))
	for _, item := range value.Items {
		items = append(items, itemView{item.ProductID, item.ProductName, json.RawMessage(item.OrderPrice.String()), item.Quantity, json.RawMessage(item.Amount().String())})
	}
	r.respond(c, 200, orderDetailView{orderResponse(value, true), items}, err)
}

func (r routes) orderCancel(c *gin.Context)  { r.changeOrder(c, order.Canceled, true) }
func (r routes) orderShip(c *gin.Context)    { r.changeOrder(c, order.Shipping, false) }
func (r routes) orderDeliver(c *gin.Context) { r.changeOrder(c, order.Delivered, false) }

func (r routes) changeOrder(c *gin.Context, status order.Status, owned bool) {
	logRequest(c, nil)
	id, ok := positive(c.Param("orderId"))
	memberID, memberOK := requestMember(c, owned)
	if !ok || !memberOK {
		invalidRequest(c)
		return
	}
	err := r.orders.ChangeStatus(c.Request.Context(), id, memberID, status)
	r.respond(c, 200, nil, err)
}

func requestMember(c *gin.Context, owned bool) (int64, bool) {
	if !owned {
		return 0, true
	}
	return positive(c.GetHeader("User-Id"))
}

func statusFilter(raw string) (order.Status, bool) {
	switch order.Status(raw) {
	case "", order.Ordered, order.Shipping, order.Delivered, order.Canceled:
		return order.Status(raw), true
	default:
		return "", false
	}
}

func (r routes) orderList(c *gin.Context) {
	logRequest(c, nil)
	memberID, memberOK := requestMember(c, true)
	status, statusOK := statusFilter(c.Query("status"))
	size, sizeOK := listSize(c.Query("size"))
	var page uint64
	var pageErr error
	if raw := c.Query("page"); raw != "" {
		page, pageErr = strconv.ParseUint(raw, 10, 32)
	}
	if !memberOK || !statusOK || !sizeOK || pageErr != nil || page > 21474836 {
		invalidRequest(c)
		return
	}
	result, err := r.orders.List(c.Request.Context(), memberID, status, int(page), size)
	content := make([]orderView, 0, len(result.Content))
	for _, item := range result.Content {
		content = append(content, orderResponse(item, false))
	}
	pages := (result.Total + int64(size) - 1) / int64(size)
	r.respond(c, 200, gin.H{"content": content, "currentPage": page, "totalPages": pages, "totalElements": result.Total,
		"size": size, "hasNext": int64(page)+1 < pages, "hasPrevious": page > 0}, err)
}

func (r routes) orderListAll(c *gin.Context) {
	logRequest(c, nil)
	status, statusOK := statusFilter(c.Query("status"))
	size, sizeOK := listSize(c.Query("size"))
	before, idOK := optionalID(c.Query("lastOrderId"))
	if !statusOK || !sizeOK || !idOK {
		invalidRequest(c)
		return
	}
	result, err := r.orders.ListAll(c.Request.Context(), status, before, size)
	content := make([]orderView, 0, len(result.Content))
	for _, item := range result.Content {
		content = append(content, orderResponse(item, true))
	}
	r.respond(c, 200, gin.H{"content": content, "hasNext": result.HasNext}, err)
}
