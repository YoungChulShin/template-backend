package config

import (
	"fmt"
	"os"
	"strings"
	"time"

	"github.com/caarlos0/env/v11"
)

type Config struct {
	MaxConcurrent int      `env:"MAX_CONCURRENT_REQUESTS" envDefault:"500"`
	MaxBodyBytes  int64    `env:"MAX_BODY_BYTES" envDefault:"1048576"`
	LogBodyBytes  int      `env:"LOG_BODY_BYTES" envDefault:"10240"`
	LogBodyRunes  int      `env:"LOG_BODY_CHARACTERS" envDefault:"2000"`
	LogText       bool     `env:"LOG_TEXT" envDefault:"false"`
	MaskedFields  []string `env:"MASKED_FIELDS,notEmpty" envDefault:"name,phoneNumber"`

	HTTPAddr        string        `env:"HTTP_ADDR,notEmpty" envDefault:":8080"`
	DBWriterAddr    string        `env:"DB_WRITER_ADDR,notEmpty" envDefault:"127.0.0.1:13306"`
	DBReaderAddr    string        `env:"DB_READER_ADDR"`
	DBUser          string        `env:"DB_USER,notEmpty" envDefault:"member"`
	DBPassword      string        `env:"DB_PASSWORD" envDefault:"member-local"`
	DBName          string        `env:"DB_NAME,notEmpty" envDefault:"member"`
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
	if raw, exists := os.LookupEnv("MASKED_FIELDS"); exists && strings.TrimSpace(raw) == "" {
		return Config{}, fmt.Errorf("MASKED_FIELDS에 가릴 필드를 지정해야 합니다")
	}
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
	if cfg.DBReaderAddr == "" {
		cfg.DBReaderAddr = cfg.DBWriterAddr
	}
	for _, setting := range []struct {
		name  string
		valid bool
	}{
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
			return Config{}, fmt.Errorf("%s 값은 0보다 커야 합니다", setting.name)
		}
	}
	return cfg, nil
}
