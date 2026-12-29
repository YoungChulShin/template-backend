package config

import (
	"fmt"
	"time"

	"github.com/caarlos0/env/v11"
)

type Config struct {
	HTTPAddr        string        `env:"HTTP_ADDR,notEmpty" envDefault:":8080"`
	DBWriterAddr    string        `env:"DB_WRITER_ADDR,notEmpty" envDefault:"127.0.0.1:13306"`
	DBReaderAddr    string        `env:"DB_READER_ADDR"`
	DBUser          string        `env:"DB_USER,notEmpty" envDefault:"member"`
	DBPassword      string        `env:"DB_PASSWORD" envDefault:"member"`
	DBName          string        `env:"DB_NAME,notEmpty" envDefault:"member"`
	DBConnectTime   time.Duration `env:"DB_CONNECT_TIMEOUT" envDefault:"3s"`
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
	if cfg.DBReaderAddr == "" {
		cfg.DBReaderAddr = cfg.DBWriterAddr
	}
	for _, setting := range []struct {
		name  string
		valid bool
	}{
		{"DB_CONNECT_TIMEOUT", cfg.DBConnectTime > 0},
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
