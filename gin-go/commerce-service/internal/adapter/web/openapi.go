package web

import (
	_ "embed"
	"net/http"

	"github.com/gin-gonic/gin"
)

//go:generate cp ../../../../../docs/api/commerce.yaml commerce.openapi.yaml

//go:embed commerce.openapi.yaml
var commerceSpec []byte

func OpenAPIRoute(router *gin.Engine) {
	router.GET("/openapi.yaml", func(c *gin.Context) {
		c.Data(http.StatusOK, "application/yaml", commerceSpec)
	})
}
