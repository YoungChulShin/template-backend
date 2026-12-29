package member

type Error struct {
	Code    string
	Message string
}

func (e *Error) Error() string {
	return e.Message
}

var (
	ErrInvalidRequest = &Error{
		Code:    "INVALID_REQUEST",
		Message: "요청 내용을 확인해 주세요.",
	}
	ErrDuplicatePhoneNumber = &Error{
		Code:    "DUPLICATE_PHONE_NUMBER",
		Message: "이미 가입된 휴대폰 번호입니다.",
	}
	ErrMemberNotFound = &Error{
		Code:    "MEMBER_NOT_FOUND",
		Message: "회원을 찾을 수 없습니다.",
	}
)
