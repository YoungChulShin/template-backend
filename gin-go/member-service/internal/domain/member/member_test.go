package member

import (
	"errors"
	"strings"
	"testing"
)

func TestParsePhoneNumberAcceptsASCIIDigitsAndHyphens(t *testing.T) {
	for _, tc := range []struct {
		input string
		want  PhoneNumber
	}{
		{"0", "0"},
		{"--010-1234-5678--", "01012345678"},
		{strings.Repeat("8-", 255), PhoneNumber(strings.Repeat("8", 255))},
	} {
		got, err := ParsePhoneNumber(tc.input)
		if err != nil || got != tc.want {
			t.Errorf("ParsePhoneNumber(%q) = %q, %v, 기대값 %q", tc.input, got, err, tc.want)
		}
	}
}

func TestParsePhoneNumberRejectsOtherCharactersAndLengths(t *testing.T) {
	for _, input := range []string{"", "--", "+1", "01 ", "1\n", "１", strings.Repeat("1", 256)} {
		if _, err := ParsePhoneNumber(input); !errors.Is(err, ErrInvalidRequest) {
			t.Errorf("ParsePhoneNumber(%q) = %v, 기대 오류 %v", input, err, ErrInvalidRequest)
		}
	}
}
