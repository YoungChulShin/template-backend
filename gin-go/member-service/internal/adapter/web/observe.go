package web

import (
	"bytes"
	"context"
	"encoding/json"
	"encoding/json/jsontext"
	"errors"
	"fmt"
	"log/slog"
	"mime"
	"net/http"
	"runtime/debug"
	"strconv"
	"strings"
	"time"

	"github.com/gin-gonic/gin"
	"go.opentelemetry.io/otel/propagation"
	"go.opentelemetry.io/otel/trace"
)

type RequestOptions struct {
	Logger        *slog.Logger
	Tracer        trace.Tracer
	MaxConcurrent int
	MaxBodyBytes  int64
	LogBodyBytes  int
	LogBodyRunes  int
	MaskedFields  []string
}

const requestLogKey = "web.request_log"

type requestLog struct {
	logger  *slog.Logger
	fields  []any
	options RequestOptions
	start   time.Time
	written bool
}

func traceRequests(tracer trace.Tracer) gin.HandlerFunc {
	propagationFormat := propagation.TraceContext{}
	return func(c *gin.Context) {
		ctx := propagationFormat.Extract(c.Request.Context(), propagation.HeaderCarrier(c.Request.Header))
		ctx, span := tracer.Start(ctx, "HTTP "+c.Request.Method, trace.WithSpanKind(trace.SpanKindServer))
		defer span.End()
		c.Request = c.Request.WithContext(ctx)
		c.Header("Trace-Id", span.SpanContext().TraceID().String())
		c.Next()
	}
}

func logRequests(options RequestOptions) gin.HandlerFunc {
	return func(c *gin.Context) {
		if !isAPI(c) {
			c.Next()
			return
		}

		span := trace.SpanContextFromContext(c.Request.Context())
		pattern := strings.ReplaceAll(c.FullPath(), ":memberId", "{memberId}")
		path := pattern
		if path == "" {
			path = "/api/**"
		}
		fields := []any{"http_method", c.Request.Method, "url_path", path}
		if pattern != "" {
			fields = append(fields, "url_pattern", pattern)
		}
		if id, err := strconv.ParseUint(c.GetHeader("User-Id"), 10, 63); err == nil {
			fields = append(fields, "user_id", id)
		}
		state := &requestLog{
			logger: options.Logger.With("trace_id", span.TraceID().String(), "span_id", span.SpanID().String()),
			fields: fields, options: options, start: time.Now(),
		}
		c.Set(requestLogKey, state)

		writer := &observedResponse{ResponseWriter: c.Writer}
		c.Writer = writer
		c.Next()

		logRequest(c, nil)
		status := c.Writer.Status()
		response := append(state.fields, "http_status", status, "elapsed_ms", time.Since(state.start).Milliseconds())
		if typ, _, err := mime.ParseMediaType(c.Writer.Header().Get("Content-Type")); err == nil && typ == "application/json" {
			if masked := maskedJSON(writer.body.Bytes(), options.MaskedFields, options.LogBodyRunes); masked != "" {
				response = append(response, "response_body", masked)
			}
		}
		level := slog.LevelInfo
		if status >= 500 {
			level = slog.LevelError
		}
		state.logger.Log(c.Request.Context(), level, "응답을 보냈습니다", response...)
	}
}

func logRequest(c *gin.Context, content []byte) {
	value, exists := c.Get(requestLogKey)
	if !exists {
		return
	}
	state := value.(*requestLog)
	if state.written {
		return
	}
	state.written = true
	fields := state.fields
	if len(content) <= state.options.LogBodyBytes && bytes.HasPrefix(bytes.TrimSpace(content), []byte("{")) {
		if masked := maskedJSON(content, state.options.MaskedFields, state.options.LogBodyRunes); masked != "" {
			fields = append(fields, "request_body", masked)
		}
	}
	state.logger.InfoContext(c.Request.Context(), "요청을 받았습니다", fields...)
}

func logFailure(c *gin.Context, logger *slog.Logger, cause any) {
	logRequest(c, nil)
	if state, exists := c.Get(requestLogKey); exists {
		logger = state.(*requestLog).logger
	}
	fields := []any{"error_type", fmt.Sprintf("%T", cause)}
	if err, ok := cause.(error); ok {
		var detail slog.LogValuer
		if errors.As(err, &detail) {
			fields = append(fields, "database_error", detail)
		}
		switch {
		case errors.Is(err, context.DeadlineExceeded):
			fields = append(fields, "reason", "제한 시간 초과")
		case errors.Is(err, context.Canceled):
			fields = append(fields, "reason", "처리 취소")
		default:
			for next := errors.Unwrap(err); next != nil; next = errors.Unwrap(err) {
				err = next
			}
			fields[1] = fmt.Sprintf("%T", err)
		}
	}
	logger.ErrorContext(c.Request.Context(), "요청을 처리하지 못했습니다", fields...)
}

func logPanic(c *gin.Context, logger *slog.Logger, recovered any) {
	logRequest(c, nil)
	if state, exists := c.Get(requestLogKey); exists {
		logger = state.(*requestLog).logger
	}
	logger.ErrorContext(c.Request.Context(), "요청 중 예기치 못한 오류가 발생했습니다",
		"error_type", fmt.Sprintf("%T", recovered), "stack", string(debug.Stack()))
}

type observedResponse struct {
	gin.ResponseWriter
	body bytes.Buffer
}

func (w *observedResponse) Write(data []byte) (int, error) {
	n, err := w.ResponseWriter.Write(data)
	w.body.Write(data[:n])
	return n, err
}

func (w *observedResponse) WriteString(data string) (int, error) {
	n, err := w.ResponseWriter.WriteString(data)
	w.body.WriteString(data[:n])
	return n, err
}

func maskedJSON(content []byte, maskedFields []string, maxRunes int) string {
	if !jsontext.Value(content).IsValid() {
		return ""
	}
	decoder := json.NewDecoder(bytes.NewReader(content))
	decoder.UseNumber()
	var document any
	if err := decoder.Decode(&document); err != nil {
		return ""
	}
	mask(document, maskedFields)
	data, err := json.Marshal(document)
	if err != nil {
		return ""
	}
	text := string(data)
	count := 0
	for index := range text {
		if count == maxRunes {
			return text[:index]
		}
		count++
	}
	return text
}

func mask(value any, fields []string) {
	switch data := value.(type) {
	case map[string]any:
		for key, child := range data {
			if !loggableFieldName(key) {
				delete(data, key)
			} else if isMasked(key, fields) {
				data[key] = "***"
			} else {
				mask(child, fields)
			}
		}
	case []any:
		for _, child := range data {
			mask(child, fields)
		}
	}
}

func loggableFieldName(key string) bool {
	if key == "" {
		return false
	}
	for index, char := range key {
		if char == '_' || char >= 'a' && char <= 'z' || char >= 'A' && char <= 'Z' ||
			index > 0 && char >= '0' && char <= '9' {
			continue
		}
		return false
	}
	return true
}

func isMasked(key string, fields []string) bool {
	for _, field := range fields {
		if strings.EqualFold(key, field) {
			return true
		}
	}
	return false
}

func isAPI(c *gin.Context) bool {
	return strings.HasPrefix(c.Request.URL.Path, "/api/")
}

func limitRequests(maxConcurrent int) gin.HandlerFunc {
	active := make(chan struct{}, maxConcurrent)
	return func(c *gin.Context) {
		if !isAPI(c) {
			c.Next()
			return
		}
		select {
		case active <- struct{}{}:
			defer func() { <-active }()
			c.Next()
		default:
			fail(c, http.StatusServiceUnavailable, "SERVICE_UNAVAILABLE", unavailableMessage)
		}
	}
}
