package web

import (
	"errors"
	"log/slog"
	"net/http"

	app "github.com/YoungChulShin/template-backend/gin-go/member-service/internal/app/member"
	"github.com/YoungChulShin/template-backend/gin-go/member-service/internal/domain/member"
	"github.com/gin-gonic/gin"
)

const (
	internalMessage    = "일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요."
	unavailableMessage = "지금은 요청을 처리할 수 없습니다. 잠시 후 다시 시도해 주세요."
)

type envelope struct {
	Success bool       `json:"success"`
	Data    any        `json:"data"`
	Error   *errorBody `json:"error"`
}

type errorBody struct {
	Code    string `json:"code"`
	Message string `json:"message"`
}

func succeed(c *gin.Context, status int, data any) {
	c.JSON(status, envelope{Success: true, Data: data})
}

func fail(c *gin.Context, status int, code, message string) {
	logRequest(c, nil)
	c.AbortWithStatusJSON(status, envelope{Error: &errorBody{Code: code, Message: message}})
}

func writeError(c *gin.Context, logger *slog.Logger, err error) {
	switch {
	case errors.Is(err, member.ErrInvalidRequest):
		invalidRequest(c)
	case errors.Is(err, member.ErrDuplicatePhoneNumber):
		fail(c, http.StatusConflict, member.ErrDuplicatePhoneNumber.Code, member.ErrDuplicatePhoneNumber.Message)
	case errors.Is(err, member.ErrMemberNotFound):
		fail(c, http.StatusNotFound, member.ErrMemberNotFound.Code, member.ErrMemberNotFound.Message)
	case errors.Is(err, app.ErrUnavailable):
		logFailure(c, logger, err)
		fail(c, http.StatusServiceUnavailable, "SERVICE_UNAVAILABLE", unavailableMessage)
	default:
		logFailure(c, logger, err)
		fail(c, http.StatusInternalServerError, "INTERNAL_ERROR", internalMessage)
	}
}

func invalidRequest(c *gin.Context) {
	fail(c, http.StatusBadRequest, member.ErrInvalidRequest.Code, member.ErrInvalidRequest.Message)
}
