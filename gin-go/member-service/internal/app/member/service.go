package member

import (
	"context"
	"time"

	"github.com/YoungChulShin/template-backend/gin-go/member-service/internal/domain/member"
)

type Service struct {
	reader MemberReader
	tx     Transaction
}

func New(reader MemberReader, tx Transaction) *Service {
	return &Service{reader: reader, tx: tx}
}

func (s *Service) Register(ctx context.Context, name, phone string, gender member.Gender) (int64, error) {
	newMember, err := member.New(name, phone, gender, time.Now())
	if err != nil {
		return 0, err
	}

	var id int64
	err = s.tx.Write(context.WithoutCancel(ctx), func(stores Stores) error {
		newID, insertErr := stores.Members.Insert(newMember)
		id = newID
		return insertErr
	})
	if err != nil {
		return 0, err
	}
	return id, nil
}

func (s *Service) Login(ctx context.Context, rawPhone string) (member.Member, error) {
	phone, err := member.ParsePhoneNumber(rawPhone)
	if err != nil {
		return member.Member{}, err
	}
	return s.reader.FindByPhoneNumber(ctx, phone)
}

func (s *Service) Find(ctx context.Context, id int64) (member.Member, error) {
	return s.reader.FindByID(ctx, id)
}
