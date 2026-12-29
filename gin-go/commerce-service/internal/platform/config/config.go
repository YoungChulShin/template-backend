package config

import (
	"fmt"
	"net/url"
	"strings"
	"time"

	"github.com/caarlos0/env/v11"
)

type Config struct {
	RedisAddr            string        `env:"REDIS_ADDR,notEmpty" envDefault:"127.0.0.1:16379"`
	RedisDatabase        int           `env:"REDIS_DB" envDefault:"0"`
	RedisPassword        string        `env:"REDIS_PASSWORD"`
	RedisConnect         time.Duration `env:"REDIS_CONNECT_TIMEOUT" envDefault:"500ms"`
	RedisCommand         time.Duration `env:"REDIS_COMMAND_TIMEOUT" envDefault:"300ms"`
	ProductCacheTTL      time.Duration `env:"PRODUCT_CACHE_TTL" envDefault:"1m"`
	OrderKeyTTL          time.Duration `env:"ORDER_KEY_TTL" envDefault:"1m"`
	MemberURL            string        `env:"MEMBER_URL,notEmpty" envDefault:"http://127.0.0.1:8080"`
	MemberConnect        time.Duration `env:"MEMBER_CONNECT_TIMEOUT" envDefault:"1s"`
	MemberResponse       time.Duration `env:"MEMBER_RESPONSE_TIMEOUT" envDefault:"3s"`
	MemberRetryWait      time.Duration `env:"MEMBER_RETRY_WAIT" envDefault:"100ms"`
	MemberRetries        int           `env:"MEMBER_RETRIES" envDefault:"1"`
	MemberMaxCalls       int           `env:"MEMBER_MAX_CALLS" envDefault:"50"`
	MemberCacheTTL       time.Duration `env:"MEMBER_CACHE_TTL" envDefault:"1m"`
	MemberCacheSize      int           `env:"MEMBER_CACHE_SIZE" envDefault:"10000"`
	BreakerWindow        int           `env:"MEMBER_BREAKER_WINDOW" envDefault:"20"`
	BreakerMinimum       int           `env:"MEMBER_BREAKER_MINIMUM" envDefault:"10"`
	BreakerRatio         float64       `env:"MEMBER_BREAKER_RATIO" envDefault:"0.5"`
	BreakerSlow          time.Duration `env:"MEMBER_BREAKER_SLOW" envDefault:"2s"`
	BreakerOpen          time.Duration `env:"MEMBER_BREAKER_OPEN" envDefault:"10s"`
	BreakerProbes        int           `env:"MEMBER_BREAKER_PROBES" envDefault:"3"`
	NotificationLimit    int           `env:"NOTIFICATION_LIMIT" envDefault:"100"`
	NotificationShutdown time.Duration `env:"NOTIFICATION_SHUTDOWN_TIMEOUT" envDefault:"10s"`

	MaxConcurrent int      `env:"MAX_CONCURRENT_REQUESTS" envDefault:"500"`
	MaxBodyBytes  int64    `env:"MAX_BODY_BYTES" envDefault:"1048576"`
	LogBodyBytes  int      `env:"LOG_BODY_BYTES" envDefault:"10240"`
	LogBodyRunes  int      `env:"LOG_BODY_CHARACTERS" envDefault:"2000"`
	LogText       bool     `env:"LOG_TEXT" envDefault:"false"`
	MaskedFields  []string `env:"MASKED_FIELDS" envDefault:""`

	HTTPAddr        string        `env:"HTTP_ADDR,notEmpty" envDefault:":8080"`
	DBWriterAddr    string        `env:"DB_WRITER_ADDR,notEmpty" envDefault:"127.0.0.1:13306"`
	DBReaderAddr    string        `env:"DB_READER_ADDR"`
	DBUser          string        `env:"DB_USER,notEmpty" envDefault:"commerce"`
	DBPassword      string        `env:"DB_PASSWORD" envDefault:"commerce-local"`
	DBName          string        `env:"DB_NAME,notEmpty" envDefault:"commerce"`
	DBRunMigrations bool          `env:"DB_RUN_MIGRATIONS" envDefault:"true"`
	DBConnectTime   time.Duration `env:"DB_CONNECT_TIMEOUT" envDefault:"3s"`
	DBTransaction   time.Duration `env:"DB_TRANSACTION_TIMEOUT" envDefault:"5s"`
	DBQuery         time.Duration `env:"DB_QUERY_TIMEOUT" envDefault:"3s"`
	DBIOTimeout     time.Duration `env:"DB_IO_TIMEOUT" envDefault:"10s"`
	DBPoolWait      time.Duration `env:"DB_POOL_WAIT" envDefault:"3s"`
	DBWriterMaxOpen int           `env:"DB_WRITER_MAX_OPEN" envDefault:"10"`
	DBReaderMaxOpen int           `env:"DB_READER_MAX_OPEN" envDefault:"10"`
	ShutdownTime    time.Duration `env:"SHUTDOWN_TIMEOUT" envDefault:"30s"`
}

func Load() (Config, error) {
	cfg, err := env.ParseAs[Config]()
	if err != nil {
		return Config{}, fmt.Errorf("환경 변수 읽기: %w", err)
	}
	for index, field := range cfg.MaskedFields {
		cfg.MaskedFields[index] = strings.TrimSpace(field)
		if cfg.MaskedFields[index] == "" {
			return Config{}, fmt.Errorf("MASKED_FIELDS에 빈 필드 이름을 넣을 수 없습니다")
		}
	}
	memberURL, err := url.Parse(cfg.MemberURL)
	if err != nil || (memberURL.Scheme != "http" && memberURL.Scheme != "https") || memberURL.Host == "" ||
		memberURL.RawQuery != "" || memberURL.Fragment != "" {
		return Config{}, fmt.Errorf("MEMBER_URL에는 HTTP 서비스 주소를 지정해야 합니다")
	}
	if cfg.DBReaderAddr == "" {
		cfg.DBReaderAddr = cfg.DBWriterAddr
	}
	for _, setting := range []struct {
		name  string
		valid bool
	}{
		{"REDIS_DB", cfg.RedisDatabase >= 0},
		{"REDIS_CONNECT_TIMEOUT", cfg.RedisConnect > 0},
		{"REDIS_COMMAND_TIMEOUT", cfg.RedisCommand > 0},
		{"PRODUCT_CACHE_TTL", cfg.ProductCacheTTL > 0},
		{"ORDER_KEY_TTL", cfg.OrderKeyTTL > 0},
		{"MEMBER_CONNECT_TIMEOUT", cfg.MemberConnect > 0},
		{"MEMBER_RESPONSE_TIMEOUT", cfg.MemberResponse > 0},
		{"MEMBER_RETRY_WAIT", cfg.MemberRetryWait > 0},
		{"MEMBER_RETRIES", cfg.MemberRetries >= 0},
		{"MEMBER_MAX_CALLS", cfg.MemberMaxCalls > 0},
		{"MEMBER_CACHE_TTL", cfg.MemberCacheTTL > 0},
		{"MEMBER_CACHE_SIZE", cfg.MemberCacheSize > 0},
		{"MEMBER_BREAKER_WINDOW", cfg.BreakerWindow > 0},
		{"MEMBER_BREAKER_MINIMUM", cfg.BreakerMinimum > 0 && cfg.BreakerMinimum <= cfg.BreakerWindow},
		{"MEMBER_BREAKER_RATIO", cfg.BreakerRatio > 0 && cfg.BreakerRatio <= 1},
		{"MEMBER_BREAKER_SLOW", cfg.BreakerSlow > 0},
		{"MEMBER_BREAKER_OPEN", cfg.BreakerOpen > 0},
		{"MEMBER_BREAKER_PROBES", cfg.BreakerProbes > 0},
		{"NOTIFICATION_LIMIT", cfg.NotificationLimit > 0},
		{"NOTIFICATION_SHUTDOWN_TIMEOUT", cfg.NotificationShutdown > 0},
		{"MAX_CONCURRENT_REQUESTS", cfg.MaxConcurrent > 0},
		{"MAX_BODY_BYTES", cfg.MaxBodyBytes > 0},
		{"LOG_BODY_BYTES", cfg.LogBodyBytes > 0},
		{"LOG_BODY_CHARACTERS", cfg.LogBodyRunes > 0},
		{"DB_CONNECT_TIMEOUT", cfg.DBConnectTime > 0},
		{"DB_TRANSACTION_TIMEOUT", cfg.DBTransaction > 0},
		{"DB_QUERY_TIMEOUT", cfg.DBQuery > 0},
		{"DB_IO_TIMEOUT", cfg.DBIOTimeout > 0},
		{"DB_POOL_WAIT", cfg.DBPoolWait > 0},
		{"DB_WRITER_MAX_OPEN", cfg.DBWriterMaxOpen > 0},
		{"DB_READER_MAX_OPEN", cfg.DBReaderMaxOpen > 0},
		{"SHUTDOWN_TIMEOUT", cfg.ShutdownTime > 0},
	} {
		if !setting.valid {
			return Config{}, fmt.Errorf("%s 값이 허용 범위를 벗어났습니다", setting.name)
		}
	}
	return cfg, nil
}
