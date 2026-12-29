package web

import (
	"encoding/json/v2"
	"errors"
	"io"
	"mime"
	"net/http"
	"strconv"
	"strings"

	"github.com/YoungChulShin/template-backend/gin-go/commerce-service/internal/domain/fault"
	"github.com/gin-gonic/gin"
	"github.com/go-playground/validator/v10"
)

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
		fail(c, http.StatusNotAcceptable, fault.Invalid.Code, fault.Invalid.Message)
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
			fail(c, http.StatusRequestEntityTooLarge, fault.Invalid.Code, fault.Invalid.Message)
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
