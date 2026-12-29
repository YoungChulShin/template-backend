package main

import (
	"context"
	"database/sql"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"strings"
	"testing"
	"time"

	"github.com/stretchr/testify/require"
)

type apiResult struct {
	Status  int
	Allow   string
	TraceID string
	Body    []byte
}

func request(ctx context.Context, client *http.Client, method, url, contentType, accept, body string) (apiResult, error) {
	req, err := http.NewRequestWithContext(ctx, method, url, strings.NewReader(body))
	if err != nil {
		return apiResult{}, err
	}
	if contentType != "" {
		req.Header.Set("Content-Type", contentType)
	}
	if accept != "" {
		req.Header.Set("Accept", accept)
	}
	res, err := client.Do(req)
	if err != nil {
		return apiResult{}, err
	}
	defer func() { _ = res.Body.Close() }()
	content, err := io.ReadAll(res.Body)
	return apiResult{Status: res.StatusCode, Allow: res.Header.Get("Allow"), TraceID: res.Header.Get("Trace-Id"), Body: content}, err
}

func callMember(t *testing.T, client *http.Client, method, url, ct, accept, body string) apiResult {
	t.Helper()
	result, err := request(t.Context(), client, method, url, ct, accept, body)
	require.NoError(t, err)
	return result
}

func requireAPIError(t *testing.T, result apiResult, status int, code string) {
	t.Helper()
	require.Equal(t, status, result.Status, string(result.Body))
	var response struct {
		Success bool
		Data    json.RawMessage
		Error   struct {
			Code    string
			Message string
		}
	}
	require.NoError(t, json.Unmarshal(result.Body, &response))
	require.False(t, response.Success)
	require.Equal(t, "null", string(response.Data))
	require.Equal(t, code, response.Error.Code)
	require.NotEmpty(t, response.Error.Message)
}

func registerBody(phone string) string {
	return fmt.Sprintf(`{"name":" 테스트 🙂 ","phoneNumber":%q,"gender":"FEMALE"}`, phone)
}

func checkMemberAPI(t *testing.T, db *sql.DB, base string, client *http.Client) {
	const jsonType = "application/json"
	members := base + "/api/v1/members"
	register := func(t *testing.T, phone string) apiResult {
		t.Helper()
		return callMember(t, client, http.MethodPost, members, jsonType, "", registerBody(phone))
	}

	t.Run("가입 로그인 조회와 감사 시각", func(t *testing.T) {
		created := register(t, "01--2345")
		require.Equal(t, 201, created.Status, string(created.Body))
		var result struct {
			Data struct{ ID int64 }
		}
		require.NoError(t, json.Unmarshal(created.Body, &result))
		id := result.Data.ID
		require.Positive(t, id)
		require.JSONEq(t, fmt.Sprintf(`{"success":true,"data":{"id":%d},"error":null}`, id), string(created.Body))

		var registered, createdAt, updatedAt time.Time
		require.NoError(t, db.QueryRowContext(t.Context(),
			"SELECT registered_at, created_at, updated_at FROM members WHERE id = ?", id).Scan(&registered, &createdAt, &updatedAt))
		require.Equal(t, createdAt, updatedAt)
		require.Equal(t, 0, registered.Nanosecond()%1000)
		require.WithinDuration(t, time.Now().UTC(), registered, 10*time.Second)
		var zone string
		require.NoError(t, db.QueryRowContext(t.Context(), "SELECT @@session.time_zone").Scan(&zone))
		require.Equal(t, "+09:00", zone)
		want := fmt.Sprintf(`{"success":true,"data":{"id":%d,"name":" 테스트 🙂 ","phoneNumber":"012345","gender":"FEMALE","registeredAt":%q},"error":null}`,
			id, registered.UTC().Format(time.RFC3339Nano))
		found := callMember(t, client, http.MethodGet, fmt.Sprintf("%s/%d", members, id), "text/plain", "", "무시")
		require.Equal(t, 200, found.Status)
		require.JSONEq(t, want, string(found.Body))
		login := callMember(t, client, http.MethodPost, members+"/login", "application/json; charset=iso-8859-1", "",
			`{"phoneNumber":"--012345","PhoneNumber":0,"extra":{"foo":true}}`)
		require.Equal(t, 200, login.Status, string(login.Body))
		require.JSONEq(t, want, string(login.Body))
	})
	t.Run("잘못된 요청과 쓰기 금지", func(t *testing.T) {
		count := func() int {
			var total int
			require.NoError(t, db.QueryRowContext(t.Context(), "SELECT COUNT(*) FROM members").Scan(&total))
			return total
		}
		before := count()
		for _, invalid := range []string{
			`{"name":"박","phoneNumber":"927","phoneNumber":"928","gender":"FEMALE"}`,
			`{"name":"박","phoneNumber":"927","gender":"FEMALE","extra":{"x":1,"x":2}}`,
			`{"name":"박","PhoneNumber":"927","gender":"FEMALE"}`,
			`{"name":"박","phoneNumber":927,"gender":"FEMALE"}`,
			`{"name":"박","phoneNumber":"927","gender":"female"}`,
			`{"name":"　\u001c","phoneNumber":"927","gender":"FEMALE"}`,
			registerBody("927") + "{}",
			strings.Replace(registerBody("927"), "테스트", "\xff", 1),
			`null`,
		} {
			result := callMember(t, client, http.MethodPost, members, jsonType, "", invalid)
			requireAPIError(t, result, 400, "INVALID_REQUEST")
		}
		for _, path := range []string{"/0", "/+1", "/1.0", "/9223372036854775808", "/login"} {
			requireAPIError(t, callMember(t, client, http.MethodGet, members+path, "", "", ""), 400, "INVALID_REQUEST")
		}
		requireAPIError(t, callMember(t, client, http.MethodPost, members, "", "", registerBody("927")), 415, "UNSUPPORTED_MEDIA_TYPE")
		requireAPIError(t, callMember(t, client, http.MethodPost, members, jsonType, "application/json;q=0, */*;q=1", registerBody("927")), 406, "INVALID_REQUEST")
		requireAPIError(t, callMember(t, client, http.MethodGet, members+"/9223372036854775807", "", "", ""), 404, "MEMBER_NOT_FOUND")
		requireAPIError(t, callMember(t, client, http.MethodPost, members+"/login", jsonType, "", `{"phoneNumber":"99"}`), 404, "MEMBER_NOT_FOUND")
		requireAPIError(t, callMember(t, client, http.MethodGet, members+"/", "", "", ""), 404, "RESOURCE_NOT_FOUND")
		method := callMember(t, client, http.MethodPut, members, "", "", "")
		requireAPIError(t, method, 405, "METHOD_NOT_ALLOWED")
		require.Equal(t, "POST", method.Allow)
		require.Equal(t, before, count())
		allowedName := callMember(t, client, http.MethodPost, members, jsonType, "",
			`{"name":"\u00a0","phoneNumber":"927","gender":"MALE"}`)
		require.Equal(t, 201, allowedName.Status, string(allowedName.Body))
	})
	t.Run("기본 본문 한도와 추적 번호", func(t *testing.T) {
		const limit = 1048576
		const prefix = `{"name":"한도 확인","phoneNumber":"956","gender":"MALE","extra":"`
		const suffix = `"}`
		filler := strings.Repeat("a", limit-len(prefix)-len(suffix))
		accepted := callMember(t, client, http.MethodPost, members, jsonType, "", prefix+filler+suffix)
		require.Equal(t, 201, accepted.Status, string(accepted.Body))
		require.Len(t, accepted.TraceID, 32)
		rejected := callMember(t, client, http.MethodPost, members, jsonType, "", prefix+filler+"a"+suffix)
		requireAPIError(t, rejected, 413, "INVALID_REQUEST")
		require.Len(t, rejected.TraceID, 32)
	})

	t.Run("내부 오류 응답", func(t *testing.T) {
		_, err := db.ExecContext(t.Context(), "RENAME TABLE members TO members_hidden")
		require.NoError(t, err)
		defer func() {
			_, err := db.ExecContext(t.Context(), "RENAME TABLE members_hidden TO members")
			require.NoError(t, err)
		}()
		result := callMember(t, client, http.MethodGet, members+"/1", "", "", "")
		require.Equal(t, 500, result.Status)
		require.JSONEq(t, `{"success":false,"data":null,"error":{"code":"INTERNAL_ERROR","message":"일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요."}}`, string(result.Body))
	})

	t.Run("동시 중복 가입", func(t *testing.T) {
		first := beginRegister(t.Context(), client, members, "928")
		second := beginRegister(t.Context(), client, members, "9-28")
		results := []int{(<-first).result.Status, (<-second).result.Status}
		require.ElementsMatch(t, []int{201, 409}, results)
	})
	t.Run("잠금 타임아웃과 서버 쿼리 중단", func(t *testing.T) {
		unlock := lockMembers(t, db)
		defer unlock()
		start := time.Now()
		result := register(t, "929")
		requireAPIError(t, result, 503, "SERVICE_UNAVAILABLE")
		require.Less(t, time.Since(start), 8*time.Second)
		require.Equal(t, 0, waitingInserts(t, db))
	})
	t.Run("연결 풀 포화와 회복", func(t *testing.T) {
		unlock := lockMembers(t, db)
		defer unlock()
		first := beginRegister(t.Context(), client, members, "930")
		second := beginRegister(t.Context(), client, members, "931")
		require.Eventually(t, func() bool { return waitingInserts(t, db) == 2 }, 2*time.Second, 20*time.Millisecond)
		start := time.Now()
		requireAPIError(t, register(t, "932"), 503, "SERVICE_UNAVAILABLE")
		elapsed := time.Since(start)
		require.GreaterOrEqual(t, elapsed, 900*time.Millisecond)
		require.Less(t, elapsed, 3*time.Second)
		mustHealth(t, client, base+"/actuator/health", http.StatusServiceUnavailable, "DOWN")
		unlock()
		for _, outcome := range []requestOutcome{<-first, <-second} {
			require.NoError(t, outcome.err)
			require.Equal(t, 201, outcome.result.Status, string(outcome.result.Body))
		}
		require.Equal(t, 201, register(t, "932").Status)
	})
	t.Run("reader 풀 포화와 회복", func(t *testing.T) {
		unlock := lockMembers(t, db)
		defer unlock()
		url := members + "/1"
		pending := make(chan requestOutcome, 2)
		for range cap(pending) {
			go func() {
				result, err := request(t.Context(), client, http.MethodGet, url, "", "", "")
				pending <- requestOutcome{result, err}
			}()
		}
		require.Eventually(t, func() bool {
			return waitingStatements(t, db, "SELECT * FROM `members`%") == 2
		}, 2*time.Second, 20*time.Millisecond)
		start := time.Now()
		requireAPIError(t, callMember(t, client, http.MethodGet, url, "", "", ""), 503, "SERVICE_UNAVAILABLE")
		require.GreaterOrEqual(t, time.Since(start), 900*time.Millisecond)
		unlock()
		for range cap(pending) {
			outcome := <-pending
			require.NoError(t, outcome.err)
			require.Equal(t, 200, outcome.result.Status, string(outcome.result.Body))
		}
		require.Equal(t, 200, callMember(t, client, http.MethodGet, url, "", "", "").Status)
	})

	t.Run("클라이언트가 끊어도 가입 완료", func(t *testing.T) {
		unlock := lockMembers(t, db)
		defer unlock()
		ctx, cancel := context.WithCancel(t.Context())
		defer cancel()
		pending := beginRegister(ctx, client, members, "933")
		require.Eventually(t, func() bool { return waitingInserts(t, db) == 1 }, 2*time.Second, 20*time.Millisecond)
		cancel()
		require.ErrorIs(t, (<-pending).err, context.Canceled)
		unlock()
		require.Eventually(t, func() bool {
			var saved int
			err := db.QueryRowContext(t.Context(), "SELECT COUNT(*) FROM members WHERE phone_number = '933'").Scan(&saved)
			return err == nil && saved == 1
		}, 3*time.Second, 20*time.Millisecond)
	})
}

type requestOutcome struct {
	result apiResult
	err    error
}

func beginRegister(ctx context.Context, client *http.Client, members, phone string) <-chan requestOutcome {
	outcome := make(chan requestOutcome, 1)
	go func() {
		res, err := request(ctx, client, http.MethodPost, members, "application/json", "", registerBody(phone))
		outcome <- requestOutcome{res, err}
	}()
	return outcome
}

func lockMembers(t *testing.T, db *sql.DB) func() {
	t.Helper()
	conn, err := db.Conn(t.Context())
	require.NoError(t, err)
	_, err = conn.ExecContext(t.Context(), "LOCK TABLES members WRITE")
	require.NoError(t, err)
	locked := true
	return func() {
		if locked {
			locked = false
			_, err := conn.ExecContext(t.Context(), "UNLOCK TABLES")
			require.NoError(t, err)
			require.NoError(t, conn.Close())
		}
	}
}

func waitingInserts(t *testing.T, db *sql.DB) int {
	t.Helper()
	return waitingStatements(t, db, "INSERT INTO `members`%")
}

func waitingStatements(t *testing.T, db *sql.DB, pattern string) int {
	t.Helper()
	var count int
	err := db.QueryRowContext(t.Context(),
		"SELECT COUNT(*) FROM information_schema.PROCESSLIST WHERE ID <> CONNECTION_ID() AND INFO LIKE ?", pattern).Scan(&count)
	if err != nil {
		t.Error(err)
	}
	return count
}
