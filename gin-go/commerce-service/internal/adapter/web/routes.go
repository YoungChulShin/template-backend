package web

import (
	"net/http"
	"strconv"

	apporder "github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/app/order"
	appproduct "github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/app/product"
	"github.com/gin-gonic/gin"
	"github.com/go-playground/validator/v10"
)

type routes struct {
	products *appproduct.Service
	orders   *apporder.Service
	options  RequestOptions
	validate *validator.Validate
}

func Routes(router *gin.Engine, products *appproduct.Service, orders *apporder.Service, options RequestOptions) {
	r := routes{products, orders, options, validator.New(validator.WithRequiredStructEnabled())}
	router.NoRoute(func(c *gin.Context) {
		fail(c, http.StatusNotFound, "RESOURCE_NOT_FOUND", "요청한 주소를 찾을 수 없습니다.")
	})
	router.NoMethod(func(c *gin.Context) {
		fail(c, http.StatusMethodNotAllowed, "METHOD_NOT_ALLOWED", "지원하지 않는 HTTP 메서드입니다.")
	})
	api := router.Group("/api/v1", acceptJSON)
	api.GET("/products", r.productsList)
	api.GET("/products/:productId", r.productDetail)
	api.POST("/admin/products", r.productRegister)
	api.PATCH("/admin/products/:productId", r.productUpdate)
	api.DELETE("/admin/products/:productId", r.productDelete)
	api.POST("/admin/products/:productId/stop-sale", r.productStop)
	api.POST("/admin/products/:productId/resume-sale", r.productResume)
	api.POST("/orders", r.orderPlace)
	api.GET("/orders", r.orderList)
	api.GET("/orders/:orderId", r.orderDetail)
	api.POST("/orders/:orderId/cancel", r.orderCancel)
	api.GET("/admin/orders", r.orderListAll)
	api.GET("/admin/orders/:orderId", r.orderAdminDetail)
	api.POST("/admin/orders/:orderId/ship", r.orderShip)
	api.POST("/admin/orders/:orderId/deliver", r.orderDeliver)
}

func (r routes) respond(c *gin.Context, status int, data any, err error) {
	if err != nil {
		writeError(c, r.options.Logger, err)
		return
	}
	succeed(c, status, data)
}

func (r routes) read(c *gin.Context, dst any) bool {
	return readJSON(c, r.validate, dst, r.options.MaxBodyBytes)
}

func positive(raw string) (int64, bool) {
	value, err := strconv.ParseUint(raw, 10, 63)
	return int64(value), err == nil && value > 0
}

func optionalID(raw string) (int64, bool) {
	if raw == "" {
		return 0, true
	}
	return positive(raw)
}

func listSize(raw string) (int, bool) {
	if raw == "" {
		return 20, true
	}
	size, ok := positive(raw)
	return int(size), ok && size <= 100
}
