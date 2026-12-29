package member

import (
	"strings"
	"time"
)

type Gender string

const (
	Male   Gender = "MALE"
	Female Gender = "FEMALE"
)

type PhoneNumber string

func ParsePhoneNumber(input string) (PhoneNumber, error) {
	digits := strings.ReplaceAll(input, "-", "")
	if len(digits) == 0 || len(digits) > 255 {
		return "", ErrInvalidRequest
	}
	for i := range len(digits) {
		if digits[i] < '0' || digits[i] > '9' {
			return "", ErrInvalidRequest
		}
	}
	return PhoneNumber(digits), nil
}

type Member struct {
	ID           int64
	Name         string
	PhoneNumber  PhoneNumber
	Gender       Gender
	RegisteredAt time.Time
}

func New(name string, phone string, gender Gender, now time.Time) (Member, error) {
	if strings.IndexFunc(name, func(r rune) bool { return !nameSpace(r) }) < 0 {
		return Member{}, ErrInvalidRequest
	}
	phoneNumber, err := ParsePhoneNumber(phone)
	if err != nil {
		return Member{}, err
	}
	return Member{
		Name: name, PhoneNumber: phoneNumber, Gender: gender,
		RegisteredAt: now.UTC().Truncate(time.Microsecond),
	}, nil
}

func nameSpace(r rune) bool {
	return r >= '\u0009' && r <= '\u000D' ||
		r >= '\u001C' && r <= '\u0020' ||
		r >= '\u2000' && r <= '\u2006' ||
		r >= '\u2008' && r <= '\u200A' ||
		r == '\u1680' || r == '\u2028' || r == '\u2029' ||
		r == '\u205F' || r == '\u3000'
}
