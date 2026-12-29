package product

import (
	"encoding/json"
	"strconv"
	"strings"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/fault"
	"github.com/shopspring/decimal"
)

type SaleStatus string

const (
	OnSale  SaleStatus = "ON_SALE"
	Stopped SaleStatus = "STOPPED"
)

type Product struct {
	ID            int64
	Name          string
	Price         decimal.Decimal
	StockQuantity int32
	SaleStatus    SaleStatus
	Deleted       bool
}

type Slice struct {
	Content []Product
	HasNext bool
}

func ValidateName(name string) error {
	if strings.IndexFunc(name, func(r rune) bool { return !nameSpace(r) }) < 0 {
		return fault.Invalid
	}
	return nil
}

func nameSpace(r rune) bool {
	return r >= '\u0009' && r <= '\u000D' ||
		r >= '\u001C' && r <= '\u0020' ||
		r >= '\u2000' && r <= '\u2006' ||
		r >= '\u2008' && r <= '\u200A' ||
		r == '\u1680' || r == '\u2028' || r == '\u2029' ||
		r == '\u205F' || r == '\u3000'
}

func ParsePrice(raw string) (decimal.Decimal, error) {
	price, err := decimal.NewFromString(raw)
	if err != nil {
		mantissa := raw
		if index := strings.IndexAny(raw, "eE"); index >= 0 {
			mantissa = raw[:index]
		}
		if mantissa != "" && strings.Trim(mantissa, "0-.") == "" && json.Valid([]byte(raw)) {
			return decimal.Zero, nil
		}
		return decimal.Zero, fault.Invalid
	}
	if price.IsNegative() {
		return decimal.Zero, fault.Invalid
	}
	if price.IsZero() {
		return decimal.Zero, nil
	}
	digits := price.Coefficient().String()
	trimmed := strings.TrimRight(digits, "0")
	exponent := int64(price.Exponent()) + int64(len(digits)-len(trimmed))
	if exponent < -2 || int64(len(trimmed))+exponent > 17 {
		return decimal.Zero, fault.Invalid
	}
	return decimal.NewFromString(trimmed + "e" + strconv.FormatInt(exponent, 10))
}

func (p *Product) DecreaseStock(quantity int32) error {
	switch {
	case p.Deleted:
		return fault.ProductNotFound
	case p.SaleStatus != OnSale:
		return fault.ProductNotOnSale
	case p.StockQuantity < quantity:
		return fault.InsufficientStock
	default:
		p.StockQuantity -= quantity
		return nil
	}
}
