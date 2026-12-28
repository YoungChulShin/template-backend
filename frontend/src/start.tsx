import type { FormEvent } from 'react';
import { api, call } from './api';
import { useAction, useOpen } from './hooks';
import type { Session } from './session';
import { Back, ErrorMessage } from './ui';

type Props = { onStart: (session: Session) => void };

export function Start({ onStart }: Props) {
  return (
    <div className="start">
      <h1>어떻게 시작할까요?</h1>
      <div className="roles">
        <button onClick={() => (location.hash = '/login')}>
          <strong>회원</strong>
          <span>상품을 고르고 주문해요. 내 주문을 확인하고 취소할 수 있어요.</span>
        </button>
        <button onClick={() => onStart({ role: 'admin' })}>
          <strong>운영자</strong>
          <span>상품을 등록하고 관리해요. 들어온 주문을 발송해요.</span>
        </button>
      </div>
    </div>
  );
}

function PhoneNumber() {
  return (
    <label>
      휴대폰 번호
      <input name="phoneNumber" type="tel" required autoComplete="tel" placeholder="010-1234-5678" />
    </label>
  );
}

export function Login({ onStart }: Props) {
  const open = useOpen();
  const action = useAction();
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const phoneNumber = String(new FormData(event.currentTarget).get('phoneNumber'));
    action.run(async () => {
      const { id, name } = await call(api.POST('/api/v1/members/login', { body: { phoneNumber } }));
      // 기다리는 동안 다른 화면으로 갔으면 로그인하지 않는다.
      if (open.current) onStart({ role: 'member', memberId: id, name });
    });
  };

  return (
    <div className="start narrow">
      <Back to="/">처음으로</Back>
      <h1>회원 로그인</h1>
      <form onSubmit={submit}>
        <PhoneNumber />
        <button className="primary" disabled={action.pending}>
          로그인
        </button>
      </form>
      <ErrorMessage error={action.error} />
      <p>
        처음이세요? <a href="#/signup">회원 가입</a>
      </p>
    </div>
  );
}

export function SignUp({ onStart }: Props) {
  const open = useOpen();
  const action = useAction();
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const name = String(form.get('name'));
    action.run(async () => {
      const { id } = await call(
        api.POST('/api/v1/members', {
          body: {
            name,
            phoneNumber: String(form.get('phoneNumber')),
            gender: form.get('gender') as 'MALE' | 'FEMALE',
          },
        }),
      );
      if (open.current) onStart({ role: 'member', memberId: id, name });
    });
  };

  return (
    <div className="start narrow">
      <Back to="/login">로그인</Back>
      <h1>회원 가입</h1>
      <form onSubmit={submit}>
        <label>
          이름
          <input name="name" required autoComplete="name" />
        </label>
        <PhoneNumber />
        <fieldset>
          <legend>성별</legend>
          <label>
            <input type="radio" name="gender" value="FEMALE" required /> 여성
          </label>
          <label>
            <input type="radio" name="gender" value="MALE" /> 남성
          </label>
        </fieldset>
        <button className="primary" disabled={action.pending}>
          가입하고 시작하기
        </button>
      </form>
      <ErrorMessage error={action.error} />
    </div>
  );
}
