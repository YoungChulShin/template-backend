package web

import (
	"encoding/json/v2"
	"errors"
	"io"
	"log/slog"
	"mime"
	"net/http"
	"strconv"
	"strings"
	"time"

	app "github.com/YoungChulShin/template-backend/gin-go/member-service/internal/app/member"
	"github.com/YoungChulShin/template-backend/gin-go/member-service/internal/domain/member"
	"github.com/gin-gonic/gin"
	"github.com/go-playground/validator/v10"
)

type registerRequest struct {
	Name        *string        `json:"name" validate:"required,min=1,max=255"`
	PhoneNumber *string        `json:"phoneNumber" validate:"required"`
	Gender      *member.Gender `json:"gender" validate:"required,oneof=MALE FEMALE"`
}

type loginRequest struct {
	PhoneNumber *string `json:"phoneNumber" validate:"required"`
}

type memberResponse struct {
	ID           int64              `json:"id"`
	Name         string             `json:"name"`
	PhoneNumber  member.PhoneNumber `json:"phoneNumber"`
	Gender       member.Gender      `json:"gender"`
	RegisteredAt time.Time          `json:"registeredAt"`
}

func MemberRoutes(router *gin.Engine, service *app.Service, options RequestOptions) {
	validate := validator.New(validator.WithRequiredStructEnabled())
	router.NoRoute(func(c *gin.Context) {
		fail(c, http.StatusNotFound, "RESOURCE_NOT_FOUND", "요청한 주소를 찾을 수 없습니다.")
	})
	router.NoMethod(func(c *gin.Context) {
		fail(c, http.StatusMethodNotAllowed, "METHOD_NOT_ALLOWED", "지원하지 않는 HTTP 메서드입니다.")
	})

	api := router.Group("/api/v1/members")
	api.Use(acceptJSON)
	api.POST("", func(c *gin.Context) {
		var req registerRequest
		if !readJSON(c, validate, &req, options.MaxBodyBytes) {
			return
		}
		id, err := service.Register(c.Request.Context(), *req.Name, *req.PhoneNumber, *req.Gender)
		if err != nil {
			writeError(c, options.Logger, err)
			return
		}
		succeed(c, http.StatusCreated, struct {
			ID int64 `json:"id"`
		}{id})
	})
	api.POST("/login", func(c *gin.Context) {
		var req loginRequest
		if !readJSON(c, validate, &req, options.MaxBodyBytes) {
			return
		}
		result, err := service.Login(c.Request.Context(), *req.PhoneNumber)
		sendMember(c, options.Logger, result, err)
	})
	api.GET("/:memberId", func(c *gin.Context) {
		logRequest(c, nil)
		id, err := strconv.ParseUint(c.Param("memberId"), 10, 63)
		if err != nil || id == 0 {
			invalidRequest(c)
			return
		}
		result, err := service.Find(c.Request.Context(), int64(id))
		sendMember(c, options.Logger, result, err)
	})
}

func acceptJSON(c *gin.Context) {
	value := strings.Join(c.Request.Header.Values("Accept"), ",")
	if strings.Trim(value, " ,\t") == "" {
		return
	}
	bestMatch, quality := -1, 0.0
	for media := range strings.SplitSeq(value, ",") {
		typ, params, err := mime.ParseMediaType(media)
		if err != nil {
			continue
		}
		var match int
		switch typ {
		case "*/*":
			match = 0
		case "application/*":
			match = 1
		case "application/json":
			match = 2
		default:
			continue
		}
		q := 1.0
		if raw, found := params["q"]; found {
			q, err = strconv.ParseFloat(raw, 64)
			if err != nil || !(q >= 0 && q <= 1) {
				continue
			}
		}
		if match > bestMatch || (match == bestMatch && q > quality) {
			bestMatch, quality = match, q
		}
	}
	if quality == 0 {
		fail(c, http.StatusNotAcceptable, member.ErrInvalidRequest.Code, member.ErrInvalidRequest.Message)
	}
}

func readJSON(c *gin.Context, validate *validator.Validate, dst any, maxBodyBytes int64) bool {
	typ, _, err := mime.ParseMediaType(c.GetHeader("Content-Type"))
	if err != nil || typ != "application/json" {
		fail(c, http.StatusUnsupportedMediaType, "UNSUPPORTED_MEDIA_TYPE", "지원하지 않는 요청 본문 형식입니다.")
		return false
	}
	body, err := io.ReadAll(http.MaxBytesReader(c.Writer, c.Request.Body, maxBodyBytes))
	if err != nil {
		var tooLarge *http.MaxBytesError
		if errors.As(err, &tooLarge) {
			fail(c, http.StatusRequestEntityTooLarge, member.ErrInvalidRequest.Code, member.ErrInvalidRequest.Message)
		} else {
			invalidRequest(c)
		}
		return false
	}
	logRequest(c, body)
	if err := json.Unmarshal(body, dst); err != nil {
		invalidRequest(c)
		return false
	}
	if err := validate.Struct(dst); err != nil {
		invalidRequest(c)
		return false
	}
	return true
}

func sendMember(c *gin.Context, logger *slog.Logger, result member.Member, err error) {
	if err != nil {
		writeError(c, logger, err)
		return
	}
	succeed(c, http.StatusOK, memberResponse{
		ID: result.ID, Name: result.Name, PhoneNumber: result.PhoneNumber,
		Gender: result.Gender, RegisteredAt: result.RegisteredAt,
	})
}
