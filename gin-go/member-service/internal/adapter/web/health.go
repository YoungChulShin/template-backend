package web

import (
	"context"
	"net/http"

	"github.com/gin-gonic/gin"
)

func Router(healthy func(context.Context) bool, options RequestOptions) *gin.Engine {
	router := gin.New()
	router.RedirectTrailingSlash = false
	router.HandleMethodNotAllowed = true
	router.Use(
		traceRequests(options.Tracer),
		logRequests(options),
		gin.CustomRecoveryWithWriter(nil, func(c *gin.Context, recovered any) {
			logPanic(c, options.Logger, recovered)
			fail(c, http.StatusInternalServerError, "INTERNAL_ERROR", internalMessage)
		}),
		limitRequests(options.MaxConcurrent),
	)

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
