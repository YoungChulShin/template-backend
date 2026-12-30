use axum::http::HeaderMap;
use uuid::Uuid;

#[derive(Clone)]
pub struct Trace {
    pub id: String,
    pub span: String,
    flags: String,
}

impl Trace {
    pub(super) fn from_headers(headers: &HeaderMap) -> Self {
        let incoming = headers
            .get("traceparent")
            .and_then(|value| value.to_str().ok())
            .and_then(trace_parent);
        Self::from_context(incoming)
    }

    pub fn continue_from(traceparent: &str) -> Self {
        Self::from_context(trace_parent(traceparent))
    }

    fn from_context(incoming: Option<(String, String)>) -> Self {
        let (id, flags) =
            incoming.unwrap_or_else(|| (Uuid::new_v4().simple().to_string(), "00".into()));
        Self {
            id,
            span: new_span(),
            flags,
        }
    }

    pub fn outbound(&self) -> String {
        format!("00-{}-{}-{}", self.id, new_span(), self.flags)
    }
}

fn new_span() -> String {
    Uuid::new_v4().simple().to_string()[..16].to_owned()
}

fn trace_parent(value: &str) -> Option<(String, String)> {
    let mut parts = value.split('-');
    let (version, trace, parent, flags) =
        (parts.next()?, parts.next()?, parts.next()?, parts.next()?);
    let hex = |s: &str, len| {
        s.len() == len
            && s.bytes()
                .all(|b| b.is_ascii_digit() || (b'a'..=b'f').contains(&b))
    };
    if !hex(version, 2)
        || version == "ff"
        || !hex(trace, 32)
        || !hex(parent, 16)
        || !hex(flags, 2)
        || trace.bytes().all(|b| b == b'0')
        || parent.bytes().all(|b| b == b'0')
        || (version == "00" && parts.next().is_some())
    {
        return None;
    }
    Some((trace.into(), flags.into()))
}
