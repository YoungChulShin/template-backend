import type { ReactNode } from 'react';
import type { ApiError, Order, OrderStatus, SaleStatus } from './api';

export const SALE_STATUS: Record<SaleStatus, string> = { ON_SALE: '판매 중', STOPPED: '판매 중지' };
export const ORDER_STATUS: Record<OrderStatus, string> = {
  ORDERED: '주문 완료',
  SHIPPING: '배송 중',
  DELIVERED: '배송 완료',
  CANCELED: '취소',
};

export const won = (amount: number) => `${amount.toLocaleString('ko-KR')}원`;
export const time = (utc: string) =>
  new Date(utc).toLocaleString('ko-KR', { month: 'long', day: 'numeric', hour: 'numeric', minute: '2-digit' });

export function Badge({ status }: { status: OrderStatus | SaleStatus }) {
  return <span className={`badge ${status}`}>{{ ...ORDER_STATUS, ...SALE_STATUS }[status]}</span>;
}

export function ErrorMessage({ error }: { error?: ApiError }) {
  if (!error) return null;

  return (
    <p className="error" role="alert">
      {error.message}
      <small>
        {error.code}
        {error.traceId && ` · Trace-Id ${error.traceId}`}
      </small>
    </p>
  );
}

export function Tabs<S extends string>({
  labels,
  value,
  onChange,
}: {
  labels: Record<S, string>;
  value?: S;
  onChange: (status?: S) => void;
}) {
  return (
    <div className="tabs" role="group" aria-label="상태">
      <button aria-pressed={!value} onClick={() => onChange(undefined)}>
        전체
      </button>
      {(Object.keys(labels) as S[]).map((status) => (
        <button key={status} aria-pressed={value === status} onClick={() => onChange(status)}>
          {labels[status]}
        </button>
      ))}
    </div>
  );
}

export function More({ list }: { list: { hasNext: boolean; pending: boolean; loadMore: () => void } }) {
  if (!list.hasNext) return null;

  return (
    <button className="more" disabled={list.pending} onClick={list.loadMore}>
      더 보기
    </button>
  );
}

export function Back({ to, children }: { to: string; children: ReactNode }) {
  return (
    <a className="back" href={`#${to}`}>
      ← {children}
    </a>
  );
}

const STEPS: OrderStatus[] = ['ORDERED', 'SHIPPING', 'DELIVERED'];

export function OrderDetail({ order, children }: { order: Order; children?: ReactNode }) {
  return (
    <section className="panel">
      <div className="row">
        <div>
          <h1>주문 {order.orderId}</h1>
          <p className="muted">
            {time(order.orderedAt)} · 회원 {order.memberId}
          </p>
        </div>
        <Badge status={order.status} />
      </div>
      {order.status !== 'CANCELED' && (
        <ol className="steps">
          {STEPS.map((step, index) => (
            <li key={step} className={index <= STEPS.indexOf(order.status) ? 'done' : undefined}>
              {ORDER_STATUS[step]}
            </li>
          ))}
        </ol>
      )}
      <ul className="lines">
        {order.items.map((item, index) => (
          <li key={index} className="row">
            <div>
              <strong>{item.productName || `상품 ${item.productId}`}</strong>
              <p className="muted">
                {won(item.orderPrice)} × {item.quantity}개
              </p>
            </div>
            <span>{won(item.itemAmount)}</span>
          </li>
        ))}
      </ul>
      <div className="row total">
        <span>주문 총액</span>
        <strong>{won(order.totalAmount)}</strong>
      </div>
      {children}
    </section>
  );
}
