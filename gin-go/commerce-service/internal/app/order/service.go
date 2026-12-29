package order

import (
	"context"
	"errors"
	"slices"
	"time"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/fault"
	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/order"
)

type Service struct {
	history  History
	tx       Transaction
	members  MemberLookup
	requests OrderRequests
	cache    ProductInvalidator
	notifier OrderNotifier
}

func New(history History, tx Transaction, members MemberLookup, requests OrderRequests, cache ProductInvalidator, notifier OrderNotifier) *Service {
	return &Service{history, tx, members, requests, cache, notifier}
}

func (s *Service) Find(ctx context.Context, id, memberID int64) (order.Order, error) {
	return s.history.FindOrder(ctx, id, memberID)
}

func (s *Service) List(ctx context.Context, memberID int64, status order.Status, page, size int) (order.Page, error) {
	return s.history.ListOrders(ctx, memberID, status, page, size)
}

func (s *Service) ListAll(ctx context.Context, status order.Status, before int64, size int) (order.Slice, error) {
	return s.history.ListAllOrders(ctx, status, before, size)
}

func (s *Service) Place(ctx context.Context, memberID int64, key string, items []order.ItemRequest) (id int64, err error) {
	ctx = context.WithoutCancel(ctx)
	token, err := s.requests.Reserve(ctx, memberID, key)
	if err != nil {
		return 0, err
	}
	defer func() {
		if err != nil && !errors.Is(err, ErrCommitUnknown) {
			s.requests.Release(ctx, memberID, key, token)
		}
	}()

	if _, err := s.members.FindMember(ctx, memberID); err != nil {
		return 0, err
	}
	ids := make([]int64, 0, len(items))
	for _, item := range items {
		ids = append(ids, item.ProductID)
	}
	ids = sortedUnique(ids)
	err = s.tx.WriteOrders(ctx, func(store OrderWriter) error {
		products, err := store.LockProducts(ids)
		if err != nil {
			return err
		}
		placed := order.Order{
			MemberID: memberID, Status: order.Ordered, OrderedAt: time.Now().UTC().Truncate(time.Microsecond),
			Items: make([]order.Item, 0, len(items)),
		}
		for _, item := range items {
			p, ok := products[item.ProductID]
			if !ok {
				return fault.ProductNotFound
			}
			if err := p.DecreaseStock(item.Quantity); err != nil {
				return err
			}
			products[p.ID] = p
			placed.Items = append(placed.Items, order.Item{
				ProductID: p.ID, ProductName: p.Name, OrderPrice: p.Price, Quantity: item.Quantity,
			})
		}
		for _, pid := range ids {
			if err := store.SaveStock(products[pid]); err != nil {
				return err
			}
		}
		id, err = store.InsertOrder(placed)
		return err
	})
	if err != nil {
		return 0, err
	}
	s.cache.Invalidate(ctx, ids...)
	s.notifier.Submit(ctx, order.Notification{OrderID: id, MemberID: memberID, Status: order.Ordered})
	return id, nil
}

func (s *Service) ChangeStatus(ctx context.Context, id, memberID int64, status order.Status) error {
	ctx = context.WithoutCancel(ctx)
	var changed order.Order
	var ids []int64
	err := s.tx.WriteOrders(ctx, func(store OrderWriter) error {
		current, err := store.GetOrder(id, memberID)
		if err != nil {
			return err
		}
		if err := current.ChangeStatus(status); err != nil {
			return err
		}
		if err := store.UpdateOrder(current); err != nil {
			return err
		}
		changed = current
		if status != order.Canceled {
			return nil
		}
		quantities := make(map[int64]int32)
		for _, item := range current.Items {
			ids = append(ids, item.ProductID)
			quantities[item.ProductID] += item.Quantity
		}
		ids = sortedUnique(ids)
		products, err := store.LockProducts(ids)
		if err != nil {
			return err
		}
		for _, pid := range ids {
			p, ok := products[pid]
			if !ok {
				return fault.ProductNotFound
			}
			p.StockQuantity += quantities[pid]
			if err := store.SaveStock(p); err != nil {
				return err
			}
		}
		return nil
	})
	if err != nil {
		return err
	}
	if len(ids) != 0 {
		s.cache.Invalidate(ctx, ids...)
	}
	if status == order.Canceled || status == order.Shipping {
		s.notifier.Submit(ctx, order.Notification{OrderID: id, MemberID: changed.MemberID, Status: status})
	}
	return nil
}

func sortedUnique(ids []int64) []int64 {
	slices.Sort(ids)
	return slices.Compact(ids)
}
