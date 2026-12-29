package logging

import (
	"context"
	"go.opentelemetry.io/otel/trace"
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
	return slog.New(traceHandler{handler}).With("service", "commerce-service")
}

type traceHandler struct{ slog.Handler }

func (h traceHandler) Handle(ctx context.Context, record slog.Record) error {
	span := trace.SpanContextFromContext(ctx)
	if span.IsValid() {
		record.AddAttrs(slog.String("trace_id", span.TraceID().String()), slog.String("span_id", span.SpanID().String()))
	}
	return h.Handler.Handle(ctx, record)
}

func (h traceHandler) WithAttrs(attrs []slog.Attr) slog.Handler {
	return traceHandler{h.Handler.WithAttrs(attrs)}
}
func (h traceHandler) WithGroup(name string) slog.Handler {
	return traceHandler{h.Handler.WithGroup(name)}
}
