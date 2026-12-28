import { type ReactNode, StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { AdminOrder, AdminOrders, AdminProduct, AdminProducts, NewProduct } from './admin';
import { useHash } from './hooks';
import { MyOrder, MyOrders, Products } from './member';
import { type Session, useSession } from './session';
import { Login, SignUp, Start } from './start';
import './style.css';

const MENU = {
  member: [
    ['/products', '상품'],
    ['/orders', '내 주문'],
  ],
  admin: [
    ['/admin/orders', '주문 관리'],
    ['/admin/products', '상품 관리'],
  ],
};

function App() {
  const path = useHash();
  const { session, start, leave } = useSession();

  if (!session) {
    return (
      <main>
        {path === '/login' ? (
          <Login onStart={start} />
        ) : path === '/signup' ? (
          <SignUp onStart={start} />
        ) : (
          <Start onStart={start} />
        )}
      </main>
    );
  }

  return (
    <>
      <header>
        <nav>
          {MENU[session.role].map(([to, label]) => (
            <a key={to} href={`#${to}`} aria-current={path.startsWith(to) ? 'page' : undefined}>
              {label}
            </a>
          ))}
        </nav>
        <span>{session.role === 'admin' ? '운영자' : `${session.name}님`}</span>
        <button onClick={leave}>나가기</button>
      </header>
      <main>{screen(path, session)}</main>
    </>
  );
}

function screen(path: string, session: Session): ReactNode {
  const [, name, digits] = path.match(/^(.*?)(?:\/(\d+))?$/) ?? [];
  const id = Number(digits);

  if (session.role === 'admin') {
    if (name === '/admin/products/new') return <NewProduct />;
    if (name === '/admin/products') return id ? <AdminProduct key={id} id={id} /> : <AdminProducts />;
    return id ? <AdminOrder key={id} id={id} /> : <AdminOrders />;
  }
  if (name === '/orders') {
    return id ? <MyOrder key={id} id={id} memberId={session.memberId} /> : <MyOrders memberId={session.memberId} />;
  }
  return <Products memberId={session.memberId} />;
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
