package web

import (
	_ "embed"
	"net/http"

	"github.com/gin-gonic/gin"
)

//go:generate cp ../../../../../docs/api/member.yaml member.openapi.yaml

//go:embed member.openapi.yaml
var memberSpec []byte

func OpenAPIRoute(router *gin.Engine) {
	router.GET("/openapi.yaml", func(c *gin.Context) {
		c.Data(http.StatusOK, "application/yaml", memberSpec)
	})
}
