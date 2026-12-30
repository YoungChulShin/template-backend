use crate::error::Error;
use std::fmt;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Amount(i128);

impl Amount {
    pub fn price(text: &str) -> Result<Self, Error> {
        let (mantissa, exponent) = text.split_once(['e', 'E']).unwrap_or((text, "0"));
        let exponent: i64 = exponent.parse().unwrap_or_else(|_| {
            if exponent.starts_with('-') {
                i64::MIN
            } else {
                i64::MAX
            }
        });
        let negative = mantissa.starts_with('-');
        let mantissa = mantissa.trim_start_matches('-');
        let (whole, fraction) = mantissa.split_once('.').unwrap_or((mantissa, ""));
        let digits = format!("{whole}{fraction}");
        if !digits.bytes().all(|b| b.is_ascii_digit()) {
            return Err(Error::Invalid);
        }
        let digits = digits.trim_start_matches('0');
        let significant = digits.trim_end_matches('0');
        if significant.is_empty() {
            return Ok(Self(0));
        }
        let zeros = exponent
            .saturating_add(2)
            .saturating_sub(fraction.len() as i64)
            .saturating_add((digits.len() - significant.len()) as i64);
        if negative || zeros < 0 || zeros > 19_i64.saturating_sub(significant.len() as i64) {
            return Err(Error::Invalid);
        }
        let cents =
            significant.parse::<i128>().map_err(|_| Error::Invalid)? * 10_i128.pow(zeros as u32);
        Ok(Self(cents))
    }

    pub fn database(text: &str) -> Result<Self, Error> {
        let (whole, fraction) = text.split_once('.').unwrap_or((text, ""));
        let whole = whole.parse::<i128>().map_err(|_| Error::Internal)?;
        let fraction = match fraction.len() {
            0 => 0,
            1 => fraction.parse::<i128>().map_err(|_| Error::Internal)? * 10,
            2 => fraction.parse::<i128>().map_err(|_| Error::Internal)?,
            _ => return Err(Error::Internal),
        };
        Ok(Self(whole * 100 + fraction))
    }

    pub fn times(self, count: i32) -> Self {
        Self(self.0 * i128::from(count))
    }
}

impl fmt::Display for Amount {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(f, "{}.{:02}", self.0 / 100, self.0 % 100)
    }
}

impl std::iter::Sum for Amount {
    fn sum<I: Iterator<Item = Self>>(iter: I) -> Self {
        Self(iter.map(|item| item.0).sum())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn decimal_price_is_exact() {
        for (input, expected) in [
            ("99999999999999999.99", "99999999999999999.99"),
            ("1.500", "1.50"),
            ("150e-2", "1.50"),
            ("-0.00", "0.00"),
            ("0e10000", "0.00"),
        ] {
            assert_eq!(Amount::price(input).unwrap().to_string(), expected);
        }
        for input in ["-0.01", "0.001", "1e-99", "99999999999999999.991", "1e17"] {
            assert_eq!(Amount::price(input), Err(Error::Invalid));
        }
        assert_eq!(
            Amount::price("99999999999999999.99")
                .unwrap()
                .times(i32::MAX)
                .to_string(),
            "214748364699999999978525163.53"
        );
    }
}
