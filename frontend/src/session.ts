import { useState } from 'react';

export type Session = { role: 'member'; memberId: number; name: string } | { role: 'admin' };

/** 새로고침해도 유지한다. 인증이 아니라 어떤 화면을 어떤 회원으로 쓸지 기억하는 값이다. */
export function useSession() {
  const [session, setSession] = useState<Session | null>(() => JSON.parse(localStorage.getItem('session') ?? 'null'));

  return {
    session,
    start: (next: Session) => {
      localStorage.setItem('session', JSON.stringify(next));
      setSession(next);
      location.hash = next.role === 'admin' ? '/admin/orders' : '/products';
    },
    leave: () => {
      localStorage.removeItem('session');
      setSession(null);
      location.hash = '/';
    },
  };
}
