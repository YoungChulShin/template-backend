package logging

import (
	"io"
	"log/slog"
)

func New(output io.Writer, text bool) *slog.Logger {
	options := &slog.HandlerOptions{ReplaceAttr: func(groups []string, attr slog.Attr) slog.Attr {
		if len(groups) != 0 {
			return attr
		}
		switch attr.Key {
		case slog.TimeKey:
			return slog.Time("@timestamp", attr.Value.Time().UTC())
		case slog.MessageKey:
			attr.Key = "message"
		}
		return attr
	}}
	var handler slog.Handler = slog.NewJSONHandler(output, options)
	if text {
		handler = slog.NewTextHandler(output, options)
	}
	return slog.New(handler).With("service", "member-service")
}
