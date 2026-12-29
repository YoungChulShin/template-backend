package main

import (
	"bytes"
	"context"
	"errors"
	"net/http"
	"net/http/httptest"
	"os"
	"testing"

	"github.com/stretchr/testify/require"

	"github.com/YoungChulShin/template-backend/gin-go/member-service/internal/adapter/web"
)

func TestOpenAPIDocument(t *testing.T) {
	var output bytes.Buffer
	router, _ := observedRouter(t, &output)
	web.OpenAPIRoute(router)
	service := httptest.NewServer(router)
	defer service.Close()

	result, err := request(context.Background(), service.Client(), http.MethodGet, service.URL+"/openapi.yaml", "", "", "")
	require.NoError(t, err)
	require.Equal(t, 200, result.Status)
	require.Contains(t, string(result.Body), "openapi: 3.1.0")

	source, err := os.ReadFile("../../../../docs/api/member.yaml")
	if errors.Is(err, os.ErrNotExist) {
		t.Skip("공통 스펙과의 비교는 전체 저장소에서 실행합니다")
	}
	require.NoError(t, err)
	require.Equal(t, source, result.Body, "go generate ./internal/adapter/web로 사본을 갱신해야 합니다")
}
