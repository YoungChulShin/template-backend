package member

import (
	"context"
	"errors"

	"github.com/YoungChulShin/template-backend/gin-go/member-service/internal/domain/member"
)

var ErrUnavailable = errors.New("회원 저장소를 사용할 수 없습니다")

type MemberReader interface {
	FindByID(context.Context, int64) (member.Member, error)
	FindByPhoneNumber(context.Context, member.PhoneNumber) (member.Member, error)
}

type MemberWriter interface {
	Insert(member.Member) (int64, error)
}

type Stores struct {
	Members MemberWriter
}

type Transaction interface {
	Write(context.Context, func(Stores) error) error
}
