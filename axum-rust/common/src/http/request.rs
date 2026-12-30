use super::response::Error;
use axum::{
    body::{Body, to_bytes},
    extract::Request,
    http::{HeaderMap, header},
};
use serde::{
    Deserialize, Deserializer,
    de::{self, Visitor},
};
use serde_json::{Value, value::RawValue};
use std::fmt;

pub fn id(value: &str) -> Result<i64, Error> {
    if !value.bytes().all(|byte| byte.is_ascii_digit()) {
        return Err(Error::Invalid);
    }
    value
        .parse()
        .ok()
        .filter(|value| *value > 0)
        .ok_or(Error::Invalid)
}

pub fn user_id(headers: &HeaderMap) -> Result<i64, Error> {
    headers
        .get("user-id")
        .and_then(|value| value.to_str().ok())
        .ok_or(Error::Invalid)
        .and_then(id)
}

pub(super) async fn read_body(
    request: &mut Request,
    expects_json: bool,
    max: usize,
) -> Result<(Option<Value>, usize), Error> {
    if !accepts_json(request.headers()) {
        return Err(Error::NotAcceptable);
    }
    if expects_json
        && !request
            .headers()
            .get(header::CONTENT_TYPE)
            .and_then(|value| value.to_str().ok())
            .and_then(|value| value.split(';').next())
            .is_some_and(|value| value.trim().eq_ignore_ascii_case("application/json"))
    {
        return Err(Error::Media);
    }
    if request
        .headers()
        .get(header::CONTENT_LENGTH)
        .and_then(|value| value.to_str().ok())
        .and_then(|value| value.parse::<u64>().ok())
        .is_some_and(|size| size > max as u64)
    {
        return Err(Error::TooLarge);
    }
    let body = std::mem::replace(request.body_mut(), Body::empty());
    let bytes = to_bytes(body, max).await.map_err(|error| {
        match std::error::Error::source(&error)
            .and_then(|source| source.downcast_ref::<http_body_util::LengthLimitError>())
        {
            Some(_) => Error::TooLarge,
            None => Error::Invalid,
        }
    })?;
    if !expects_json {
        return Ok((None, bytes.len()));
    }
    let raw: &RawValue = serde_json::from_slice(&bytes).map_err(|_| Error::Invalid)?;
    let value = decode(raw, 0).map_err(|_| Error::Invalid)?;
    Ok((Some(value), bytes.len()))
}

fn accepts_json(headers: &HeaderMap) -> bool {
    let mut choice = None;
    let mut present = false;
    for header in headers.get_all(header::ACCEPT) {
        let Ok(header) = header.to_str() else {
            return false;
        };
        for part in header.split(',').map(str::trim).filter(|s| !s.is_empty()) {
            present = true;
            let mut segments = part.split(';');
            let media = segments.next().unwrap_or_default().trim();
            let rank = if media.eq_ignore_ascii_case("application/json") {
                3
            } else if media.eq_ignore_ascii_case("application/*") {
                2
            } else if media == "*/*" {
                1
            } else {
                continue;
            };
            let quality = segments.find_map(|value| {
                value
                    .trim()
                    .split_once('=')
                    .filter(|(key, _)| key.trim().eq_ignore_ascii_case("q"))
                    .map(|(_, q)| q.trim())
            });
            let quality: f32 = quality.map_or(1.0, |value| value.parse().unwrap_or(0.0));
            let accepted = quality > 0.0 && quality <= 1.0;
            if choice
                .is_none_or(|(prev, allowed)| rank > prev || rank == prev && accepted && !allowed)
            {
                choice = Some((rank, accepted));
            }
        }
    }
    !present || choice.is_some_and(|(_, accepted)| accepted)
}

fn decode(raw: &RawValue, depth: u8) -> Result<Value, serde_json::Error> {
    if depth >= 128 {
        return Err(de::Error::custom("JSON 중첩 한도 초과"));
    }
    struct Nested(u8);
    impl<'de> Visitor<'de> for Nested {
        type Value = Value;

        fn expecting(&self, formatter: &mut fmt::Formatter<'_>) -> fmt::Result {
            formatter.write_str("JSON 객체 또는 배열")
        }

        fn visit_map<A: de::MapAccess<'de>>(self, mut map: A) -> Result<Value, A::Error> {
            let mut fields = serde_json::Map::new();
            while let Some((name, raw)) = map.next_entry::<String, &'de RawValue>()? {
                if fields.contains_key(&name) {
                    return Err(de::Error::custom("중복 JSON 키"));
                }
                fields.insert(name, decode(raw, self.0 + 1).map_err(de::Error::custom)?);
            }
            Ok(Value::Object(fields))
        }

        fn visit_seq<A: de::SeqAccess<'de>>(self, mut array: A) -> Result<Value, A::Error> {
            let mut values = Vec::new();
            while let Some(raw) = array.next_element::<&'de RawValue>()? {
                values.push(decode(raw, self.0 + 1).map_err(de::Error::custom)?);
            }
            Ok(Value::Array(values))
        }
    }
    let mut decoder = serde_json::Deserializer::from_str(raw.get());
    match raw.get().as_bytes().first() {
        Some(b'{') => decoder.deserialize_map(Nested(depth)),
        Some(b'[') => decoder.deserialize_seq(Nested(depth)),
        _ => serde_json::from_str(raw.get()),
    }
}

pub fn parse<T: for<'de> Deserialize<'de>>(value: Value) -> Result<T, Error> {
    if !value.is_object() {
        return Err(Error::Invalid);
    }
    serde_json::from_value(value).map_err(|_| Error::Invalid)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn json_preserves_decimal_values_and_rejects_nested_duplicate_keys() {
        let raw: &RawValue =
            serde_json::from_str(r#"{"price":99999999999999999.99,"items":[{"quantity":1}]}"#)
                .unwrap();
        let value = decode(raw, 0).unwrap();
        assert_eq!(value["price"].to_string(), "99999999999999999.99");
        let raw: &RawValue = serde_json::from_str(r#"{"extra":[{"x":1,"\u0078":2}]}"#).unwrap();
        assert!(decode(raw, 0).is_err());
    }
}
