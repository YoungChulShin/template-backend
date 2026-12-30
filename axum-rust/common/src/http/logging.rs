use super::trace::Trace;
use chrono::{SecondsFormat, Utc};
use serde_json::{Value, json};
use std::{collections::HashSet, fmt};
use tracing_subscriber::{
    fmt::{FmtContext, FormatEvent, FormatFields, format::Writer},
    registry::LookupSpan,
};

pub(super) fn valid_field(s: &str) -> bool {
    let mut bytes = s.bytes();
    bytes
        .next()
        .is_some_and(|b| b.is_ascii_alphabetic() || b == b'_')
        && bytes.all(|b| b.is_ascii_alphanumeric() || b == b'_')
}

pub(super) fn logged_body(mut value: Value, redact: &HashSet<String>, filter: bool) -> Value {
    fn sanitize(value: &mut Value, redact: &HashSet<String>, filter: bool) {
        match value {
            Value::Array(items) => items
                .iter_mut()
                .for_each(|value| sanitize(value, redact, filter)),
            Value::Object(fields) => {
                if filter {
                    fields.retain(|key, _| valid_field(key));
                }
                for (key, value) in fields {
                    if redact.contains(&key.to_ascii_lowercase()) {
                        *value = json!("***");
                    } else {
                        sanitize(value, redact, filter);
                    }
                }
            }
            _ => {}
        }
    }
    sanitize(&mut value, redact, filter);
    let serialized = value.to_string();
    if serialized.chars().count() > 2000 {
        json!(serialized.chars().take(2000).collect::<String>())
    } else {
        value
    }
}

fn event(
    service: &str,
    trace: Option<&Trace>,
    level: &str,
    message: &str,
    mut fields: Value,
) -> Value {
    fields["@timestamp"] = json!(Utc::now().to_rfc3339_opts(SecondsFormat::Millis, true));
    fields["level"] = json!(level);
    fields["message"] = json!(message);
    fields["service"] = json!(service);
    if let Some(trace) = trace {
        fields["trace_id"] = json!(trace.id);
        fields["span_id"] = json!(trace.span);
    }
    fields
}

pub fn log(service: &str, trace: Option<&Trace>, level: &str, message: &str, fields: Value) {
    use std::io::Write;
    let _ = writeln!(
        std::io::stdout().lock(),
        "{}",
        event(service, trace, level, message, fields)
    );
}

pub fn init_logs(service: &'static str) {
    struct Format(&'static str);
    impl<S, N> FormatEvent<S, N> for Format
    where
        S: tracing::Subscriber + for<'a> LookupSpan<'a>,
        N: for<'a> FormatFields<'a> + 'static,
    {
        fn format_event(
            &self,
            _: &FmtContext<'_, S, N>,
            mut writer: Writer<'_>,
            entry: &tracing::Event<'_>,
        ) -> fmt::Result {
            struct Fields(Value);
            impl tracing::field::Visit for Fields {
                fn record_str(&mut self, field: &tracing::field::Field, value: &str) {
                    self.0[field.name()] = json!(value);
                }
                fn record_debug(&mut self, field: &tracing::field::Field, value: &dyn fmt::Debug) {
                    self.0[field.name()] = json!(format!("{value:?}"));
                }
            }
            let mut fields = Fields(json!({}));
            entry.record(&mut fields);
            let message = fields
                .0
                .as_object_mut()
                .and_then(|map| map.remove("message"))
                .and_then(|value| value.as_str().map(str::to_owned))
                .unwrap_or_default();
            writeln!(
                writer,
                "{}",
                event(
                    self.0,
                    None,
                    entry.metadata().level().as_str(),
                    &message,
                    fields.0
                )
            )
        }
    }
    let _ = tracing_subscriber::fmt()
        .event_format(Format(service))
        .with_max_level(tracing::Level::WARN)
        .try_init();
}
