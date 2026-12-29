package web

import (
	"encoding/json"
	"encoding/json/jsontext"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/product"
	"github.com/gin-gonic/gin"
)

type productInfo struct {
	Name  *string        `json:"name" validate:"required,min=1,max=255"`
	Price jsontext.Value `json:"price"`
}

type registerProduct struct {
	productInfo
	StockQuantity *int32 `json:"stockQuantity" validate:"required,gte=0"`
}

type productView struct {
	ID            int64              `json:"id"`
	Name          string             `json:"name"`
	Price         json.RawMessage    `json:"price"`
	StockQuantity int32              `json:"stockQuantity"`
	SaleStatus    product.SaleStatus `json:"saleStatus"`
}

func productResponse(p product.Product) productView {
	return productView{p.ID, p.Name, json.RawMessage(p.Price.String()), p.StockQuantity, p.SaleStatus}
}

func (r routes) productsList(c *gin.Context) {
	logRequest(c, nil)
	size, sizeOK := listSize(c.Query("size"))
	after, idOK := optionalID(c.Query("lastProductId"))
	status := product.SaleStatus(c.Query("saleStatus"))
	if !sizeOK || !idOK || (status != "" && status != product.OnSale && status != product.Stopped) {
		invalidRequest(c)
		return
	}
	values, err := r.products.List(c.Request.Context(), status, after, size)
	content := make([]productView, 0, len(values.Content))
	for _, p := range values.Content {
		content = append(content, productResponse(p))
	}
	r.respond(c, 200, gin.H{"content": content, "hasNext": values.HasNext}, err)
}

func (r routes) productDetail(c *gin.Context) {
	logRequest(c, nil)
	id, ok := positive(c.Param("productId"))
	if !ok {
		invalidRequest(c)
		return
	}
	p, err := r.products.Find(c.Request.Context(), id)
	r.respond(c, 200, productResponse(p), err)
}

func (r routes) productRegister(c *gin.Context) {
	var input registerProduct
	if !r.read(c, &input) {
		return
	}
	price, err := product.ParsePrice(string(input.Price))
	if err != nil || product.ValidateName(*input.Name) != nil {
		invalidRequest(c)
		return
	}
	id, err := r.products.Register(c.Request.Context(), *input.Name, price, *input.StockQuantity)
	r.respond(c, 201, gin.H{"id": id}, err)
}

func (r routes) productUpdate(c *gin.Context) {
	var input productInfo
	if !r.read(c, &input) {
		return
	}
	id, ok := positive(c.Param("productId"))
	price, err := product.ParsePrice(string(input.Price))
	if !ok || err != nil || product.ValidateName(*input.Name) != nil {
		invalidRequest(c)
		return
	}
	p, err := r.products.Update(c.Request.Context(), id, *input.Name, price)
	r.respond(c, 200, gin.H{"id": p.ID, "name": p.Name, "price": json.RawMessage(p.Price.String())}, err)
}

func (r routes) productDelete(c *gin.Context) { r.changeProduct(c, "") }
func (r routes) productStop(c *gin.Context)   { r.changeProduct(c, product.Stopped) }
func (r routes) productResume(c *gin.Context) { r.changeProduct(c, product.OnSale) }

func (r routes) changeProduct(c *gin.Context, status product.SaleStatus) {
	logRequest(c, nil)
	id, ok := positive(c.Param("productId"))
	if !ok {
		invalidRequest(c)
		return
	}
	var err error
	if status == "" {
		err = r.products.Delete(c.Request.Context(), id)
	} else {
		err = r.products.Status(c.Request.Context(), id, status)
	}
	r.respond(c, 200, nil, err)
}
