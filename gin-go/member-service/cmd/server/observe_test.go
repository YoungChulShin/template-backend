package main

import (
	"bytes"
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"regexp"
	"strings"
	"testing"
	"time"

	"github.com/gin-gonic/gin"
	"github.com/stretchr/testify/require"
	sdktrace "go.opentelemetry.io/otel/sdk/trace"

	"github.com/YoungChulShin/template-backend/gin-go/member-service/internal/adapter/web"
	"github.com/YoungChulShin/template-backend/gin-go/member-service/internal/platform/logging"
)

func observedRouter(t *testing.T, output *bytes.Buffer) (*gin.Engine, web.RequestOptions) {
	t.Helper()
	provider := sdktrace.NewTracerProvider()
	t.Cleanup(func() { require.NoError(t, provider.Shutdown(context.Background())) })
	options := web.RequestOptions{
		Tracer: provider.Tracer("tests"), Logger: logging.New(output, false),
		MaxConcurrent: 1, MaxBodyBytes: 256, LogBodyBytes: 128, LogBodyRunes: 2000,
		MaskedFields: []string{"name", "phoneNumber"},
	}
	router := web.Router(func(context.Context) bool { return true }, options)
	return router, options
}

func TestTracingAndPrivateLogs(t *testing.T) {
	var output bytes.Buffer
	router, options := observedRouter(t, &output)
	web.MemberRoutes(router, nil, options)
	router.GET("/api/sample/:memberId", func(c *gin.Context) {
		c.JSON(http.StatusOK, gin.H{"name": "비밀이름", "nested": []gin.H{{"phoneNumber": "01098765432"}}})
	})
	const traceID = "4bf92f3577b34da6a3ce929d0e0e4736"
	req := httptest.NewRequest(http.MethodGet, "/api/sample/01098765432?name=비밀이름", nil)
	req.Header.Set("Traceparent", "00-"+traceID+"-00f067aa0ba902b7-01")
	req.Header.Set("User-Id", "64")
	got := httptest.NewRecorder()
	router.ServeHTTP(got, req)
	require.Equal(t, traceID, got.Header().Get("Trace-Id"))

	bad := httptest.NewRequest(http.MethodGet, "/api/missing/비밀이름/01098765432", nil)
	bad.Header.Set("Traceparent", "00-00000000000000000000000000000000-00f067aa0ba902b7-01")
	missing := httptest.NewRecorder()
	router.ServeHTTP(missing, bad)
	require.Equal(t, 404, missing.Code)
	require.Regexp(t, regexp.MustCompile("^[a-f0-9]{32}$"), missing.Header().Get("Trace-Id"))
	require.NotEqual(t, traceID, missing.Header().Get("Trace-Id"))

	register := httptest.NewRequest(http.MethodPost, "/api/v1/members",
		strings.NewReader(`{"name":"비밀이름","PhoneNumber":"01098765432","extra":[{"name":"비밀이름"}]}`))
	register.Header.Set("Content-Type", "application/json")
	badRegister := httptest.NewRecorder()
	router.ServeHTTP(badRegister, register)
	require.Equal(t, 400, badRegister.Code)

	logs := readLogs(t, &output)
	require.Len(t, logs, 6)
	require.Equal(t, traceID, logs[0]["trace_id"])
	require.NotEqual(t, "00f067aa0ba902b7", logs[0]["span_id"])
	require.Equal(t, logs[0]["span_id"], logs[1]["span_id"])
	require.Equal(t, "/api/sample/{memberId}", logs[0]["url_pattern"])
	require.Equal(t, "/api/sample/{memberId}", logs[0]["url_path"])
	require.Equal(t, float64(64), logs[0]["user_id"])
	require.JSONEq(t, `{"name":"***","nested":[{"phoneNumber":"***"}]}`, logs[1]["response_body"].(string))
	require.Equal(t, missing.Header().Get("Trace-Id"), logs[2]["trace_id"])
	require.Equal(t, "/api/**", logs[2]["url_path"])
	require.NotContains(t, logs[2], "url_pattern")
	require.JSONEq(t, `{"name":"***","PhoneNumber":"***","extra":[{"name":"***"}]}`, logs[4]["request_body"].(string))
	require.NotContains(t, output.String(), "01098765432")
	require.NotContains(t, output.String(), "비밀이름")
}

func TestBodyLimitAndUnloggableJSON(t *testing.T) {
	var output bytes.Buffer
	router, options := observedRouter(t, &output)
	web.MemberRoutes(router, nil, options)

	for _, tc := range []struct {
		body string
		code int
	}{
		{`{"name":"비밀이름","name":"중복"}`, 400},
		{`"01098765432"`, 400},
		{`["01098765432"]`, 400},
		{`{"01098765432":1}`, 400},
		{`{"name":"비밀이름","extra":"` + strings.Repeat("a", 150) + `"}`, 400},
		{`{"name":"비밀이름","extra":"` + strings.Repeat("a", 300) + `"}`, 413},
	} {
		request := httptest.NewRequest(http.MethodPost, "/api/v1/members", strings.NewReader(tc.body))
		request.Header.Set("Content-Type", "application/json")
		recorder := httptest.NewRecorder()
		router.ServeHTTP(recorder, request)

		result := apiResult{Status: recorder.Code, Body: recorder.Body.Bytes()}
		requireAPIError(t, result, tc.code, "INVALID_REQUEST")
		require.NotEmpty(t, recorder.Header().Get("Trace-Id"))
	}

	logs := readLogs(t, &output)
	require.Len(t, logs, 12)
	for index := 0; index < len(logs); index += 2 {
		if index == 6 {
			require.Equal(t, "{}", logs[index]["request_body"])
		} else {
			require.NotContains(t, logs[index], "request_body")
		}
	}
	require.NotContains(t, output.String(), "01098765432")
	require.NotContains(t, output.String(), "비밀이름")
}

func TestConcurrencyLimitAndRecovery(t *testing.T) {
	var output bytes.Buffer
	router, options := observedRouter(t, &output)
	web.MemberRoutes(router, nil, options)

	entered := make(chan struct{}, 1)
	release := make(chan struct{})
	router.GET("/api/slow", func(c *gin.Context) {
		entered <- struct{}{}
		<-release
		c.JSON(http.StatusOK, gin.H{"ok": true})
	})
	service := httptest.NewServer(router)
	defer service.Close()
	defer close(release)

	first := make(chan requestOutcome, 1)
	client := &http.Client{Timeout: 3 * time.Second}
	go func() {
		result, err := request(t.Context(), client, http.MethodGet, service.URL+"/api/slow", "", "", "")
		first <- requestOutcome{result, err}
	}()
	select {
	case <-entered:
	case <-time.After(2 * time.Second):
		t.Fatal("첫 요청이 들어오지 않았습니다")
	}

	start := time.Now()
	rejected := httptest.NewRecorder()
	router.ServeHTTP(rejected, httptest.NewRequest(http.MethodGet, "/api/slow", nil))
	requireAPIError(t, apiResult{Status: rejected.Code, Body: rejected.Body.Bytes()}, 503, "SERVICE_UNAVAILABLE")
	require.Less(t, time.Since(start), time.Second)
	require.NotEmpty(t, rejected.Header().Get("Trace-Id"))
	mustHealth(t, client, service.URL+"/actuator/health/readiness", http.StatusOK, "UP")

	release <- struct{}{}
	outcome := <-first
	require.NoError(t, outcome.err)
	require.Equal(t, 200, outcome.result.Status)
	require.Eventually(t, func() bool {
		result := httptest.NewRecorder()
		router.ServeHTTP(result, httptest.NewRequest(http.MethodGet, "/api/unknown", nil))
		return result.Code == 404
	}, time.Second, 10*time.Millisecond)

	// 첫 HTTP 핸들러의 로그 쓰기가 끝난 후 출력을 읽는다.
	service.Close()
	logs := readLogs(t, &output)
	require.GreaterOrEqual(t, len(logs), 6)
	require.Equal(t, rejected.Header().Get("Trace-Id"), logs[0]["trace_id"])
	require.Equal(t, "ERROR", logs[1]["level"])
	require.Equal(t, float64(503), logs[1]["http_status"])
}

func TestEmptyAccept(t *testing.T) {
	var output bytes.Buffer
	router, options := observedRouter(t, &output)
	web.MemberRoutes(router, nil, options)
	req := httptest.NewRequest(http.MethodGet, "/api/v1/members/0", nil)
	req.Header.Set("Accept", "")
	res := httptest.NewRecorder()
	router.ServeHTTP(res, req)
	require.Equal(t, 400, res.Code)
}

func readLogs(t *testing.T, output *bytes.Buffer) []map[string]any {
	t.Helper()
	var result []map[string]any
	for line := range strings.SplitSeq(strings.TrimSpace(output.String()), "\n") {
		var item map[string]any
		require.NoError(t, json.Unmarshal([]byte(line), &item))
		require.Equal(t, "member-service", item["service"])
		_, err := time.Parse(time.RFC3339Nano, item["@timestamp"].(string))
		require.NoError(t, err)
		require.NotEmpty(t, item["message"])
		require.NotEmpty(t, item["span_id"])
		result = append(result, item)
	}
	return result
}
