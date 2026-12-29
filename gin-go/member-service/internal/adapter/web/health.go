package web

import (
	"context"
	"net/http"

	"github.com/gin-gonic/gin"
)

func Router(healthy func(context.Context) bool) *gin.Engine {
	router := gin.New()
	router.RedirectTrailingSlash = false
	router.HandleMethodNotAllowed = true

	up := func(c *gin.Context) {
		c.JSON(http.StatusOK, gin.H{"status": "UP"})
	}
	router.GET("/actuator/health/liveness", up)
	router.GET("/actuator/health/readiness", up)
	router.GET("/actuator/health", func(c *gin.Context) {
		if !healthy(c.Request.Context()) {
			c.JSON(http.StatusServiceUnavailable, gin.H{"status": "DOWN"})
			return
		}
		up(c)
	})
	return router
}
