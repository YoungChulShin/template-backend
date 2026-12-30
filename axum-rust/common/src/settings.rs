use anyhow::{Context, Result, ensure};
use std::{env, time::Duration};

pub fn setting(name: &str, default: &str) -> Result<String> {
    match env::var(name) {
        Ok(value) => Ok(value),
        Err(env::VarError::NotPresent) => Ok(default.to_owned()),
        Err(error) => Err(error).with_context(|| format!("{name} 설정이 잘못되었습니다")),
    }
}

pub fn limit(name: &str, default: u64) -> Result<u64> {
    let value = setting(name, &default.to_string())?
        .parse::<u64>()
        .with_context(|| format!("{name} 설정은 양의 정수여야 합니다"))?;
    ensure!(
        value > 0 && value <= u32::MAX.into(),
        "{name} 설정 범위가 잘못되었습니다"
    );
    Ok(value)
}

pub fn milliseconds(name: &str, default: u64) -> Result<Duration> {
    Ok(Duration::from_millis(limit(name, default)?))
}

pub fn flag(name: &str, default: bool) -> Result<bool> {
    setting(name, if default { "true" } else { "false" })?
        .parse()
        .with_context(|| format!("{name} 설정은 true 또는 false여야 합니다"))
}
