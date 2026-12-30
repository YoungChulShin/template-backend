use chrono::NaiveDateTime;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Gender {
    Male,
    Female,
}

impl Gender {
    pub fn parse(value: &str) -> Option<Self> {
        match value {
            "MALE" => Some(Self::Male),
            "FEMALE" => Some(Self::Female),
            _ => None,
        }
    }

    pub fn as_str(self) -> &'static str {
        match self {
            Self::Male => "MALE",
            Self::Female => "FEMALE",
        }
    }
}

#[derive(Debug)]
pub struct Member {
    pub id: i64,
    pub name: String,
    pub phone_number: String,
    pub gender: Gender,
    pub registered_at: NaiveDateTime,
}

#[derive(Debug)]
pub struct RegisterMember {
    pub name: String,
    pub phone_number: String,
    pub gender: Gender,
}

impl RegisterMember {
    pub fn new(name: String, phone_number: &str, gender: &str) -> Result<Self, Error> {
        if name.chars().count() > 255
            || !name.chars().any(|c| {
                !matches!(c,
            '\u{0009}'..='\u{000d}' | '\u{001c}'..='\u{0020}' | '\u{1680}' |
            '\u{2000}'..='\u{2006}' | '\u{2008}'..='\u{200a}' | '\u{2028}' |
            '\u{2029}' | '\u{205f}' | '\u{3000}')
            })
        {
            return Err(Error::Invalid);
        }
        Ok(Self {
            name,
            phone_number: normalize_phone(phone_number)?,
            gender: Gender::parse(gender).ok_or(Error::Invalid)?,
        })
    }
}

pub(crate) fn normalize_phone(value: &str) -> Result<String, Error> {
    if !value.bytes().all(|b| b == b'-' || b.is_ascii_digit()) {
        return Err(Error::Invalid);
    }
    let number = value.replace('-', "");
    if number.is_empty() || number.len() > 255 {
        return Err(Error::Invalid);
    }
    Ok(number)
}

#[derive(Debug, PartialEq, Eq)]
pub enum Error {
    Invalid,
    DuplicatePhone,
    Missing,
    Unavailable,
    Internal,
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn registration_validates_unicode_and_phone() {
        let member = RegisterMember::new(" 👋 ".into(), "-00-12-3-", "FEMALE").unwrap();
        assert_eq!(member.name, " 👋 ");
        assert_eq!(member.phone_number, "00123");
        for name in ["", " \u{001c}", "\u{2006}\u{2029} "] {
            assert_eq!(
                RegisterMember::new(name.into(), "123", "MALE").unwrap_err(),
                Error::Invalid
            );
        }
        assert!(RegisterMember::new("\u{202f}".into(), "1", "MALE").is_ok());
        for phone in ["", "--", "+123", "１２３", "1 23"] {
            assert_eq!(normalize_phone(phone), Err(Error::Invalid));
        }
        assert!(normalize_phone(&"1".repeat(255)).is_ok());
        assert!(normalize_phone(&"1".repeat(256)).is_err());
    }
}
