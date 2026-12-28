import { useState } from 'react';
import { api, call, type OrderStatus, type Product } from './api';
import { redirect, useAction, useLoad, useSlice } from './hooks';
import { Back, Badge, ErrorMessage, More, ORDER_STATUS, OrderDetail, Tabs, time, won } from './ui';

type Picked = Record<number, { product: Product; quantity: number }>;

export function Products({ memberId }: { memberId: number }) {
  const [picked, setPicked] = useState<Picked>({});
  const order = useAction();
  const products = useSlice((last?: Product) =>
    call(api.GET('/api/v1/products', { params: { query: { saleStatus: 'ON_SALE', lastProductId: last?.id } } })),
  );
  const pick = (product: Product, quantity: number) =>
    setPicked(({ [product.id]: _, ...others }) =>
      quantity > 0 ? { ...others, [product.id]: { product, quantity } } : others,
    );

  return (
    <>
      <h1>상품</h1>
      <ErrorMessage error={products.error} />
      {products.loaded && !products.items.length && <p className="empty">판매 중인 상품이 없습니다.</p>}
      <ul className="cards">
        {products.items.map((product) => {
          const quantity = picked[product.id]?.quantity ?? 0;
          return (
            <li key={product.id} className={quantity ? 'picked' : undefined}>
              <strong>{product.name}</strong>
              <span className="price">{won(product.price)}</span>
              <span className="muted">
                {product.stockQuantity ? `${product.stockQuantity.toLocaleString('ko-KR')}개 남음` : '품절'}
              </span>
              {quantity ? (
                <div className="stepper">
                  <button
                    aria-label={`${product.name} 하나 빼기`}
                    disabled={order.pending}
                    onClick={() => pick(product, quantity - 1)}>
                    −
                  </button>
                  <output>{quantity}</output>
                  <button
                    aria-label={`${product.name} 하나 더하기`}
                    disabled={order.pending || quantity >= product.stockQuantity}
                    onClick={() => pick(product, quantity + 1)}
                  >
                    +
                  </button>
                </div>
              ) : (
                <button disabled={order.pending || !product.stockQuantity} onClick={() => pick(product, 1)}>
                  담기
                </button>
              )}
            </li>
          );
        })}
      </ul>
      <More list={products} />
      <OrderBar memberId={memberId} picked={picked} action={order} />
    </>
  );
}

/** 끝나지 않은 주문. 다른 화면에 다녀오거나 새로고침한 뒤 같은 주문을 다시 보내도 같은 요청 키를 쓰고, 내용이 바뀌면 새 키를 만든다. */
const attempts = {
  key: (body: string) => {
    const key = sessionStorage.getItem(body) ?? crypto.randomUUID();
    sessionStorage.setItem(body, key);
    return key;
  },
  done: (body: string) => sessionStorage.removeItem(body),
};

type OrderBarProps = { memberId: number; picked: Picked; action: ReturnType<typeof useAction> };

function OrderBar({ memberId, picked, action }: OrderBarProps) {
  const lines = Object.values(picked);
  if (!lines.length) return null;

  const place = () => {
    const from = location.hash;
    action.run(async () => {
      const items = lines.map(({ product, quantity }) => ({ productId: product.id, quantity }));
      const body = JSON.stringify({ memberId, items });

      const { orderId } = await call(
        api.POST('/api/v1/orders', {
          params: { header: { 'User-Id': memberId, 'Idempotency-Key': attempts.key(body) } },
          body: { items },
        }),
      );
      attempts.done(body);
      redirect(from, `/orders/${orderId}`);
    });
  };

  return (
    <div className="order-bar">
      <ErrorMessage error={action.error} />
      <div className="row">
        <span>
          {lines.map(({ product, quantity }) => `${product.name} ${quantity}개`).join(', ')}
          <strong>{won(lines.reduce((sum, { product, quantity }) => sum + product.price * quantity, 0))}</strong>
        </span>
        <button className="primary" disabled={action.pending} onClick={place}>
          주문하기
        </button>
      </div>
    </div>
  );
}

export function MyOrders({ memberId }: { memberId: number }) {
  const [{ status, page }, setSearch] = useState<{ status?: OrderStatus; page: number }>({ page: 0 });
  const { data: orders, error } = useLoad(
    async () => ({
      status,
      ...(await call(api.GET('/api/v1/orders', { params: { header: { 'User-Id': memberId }, query: { status, page } } }))),
    }),
    [memberId, status, page],
  );
  const waiting = orders?.status !== status || orders?.currentPage !== page;

  return (
    <>
      <h1>내 주문</h1>
      <Tabs labels={ORDER_STATUS} value={status} onChange={(next) => setSearch({ status: next, page: 0 })} />
      <ErrorMessage error={error} />
      {orders && !orders.content.length && <p className="empty">주문이 없습니다.</p>}
      <ul className="list">
        {orders?.content.map((order) => (
          <li key={order.orderId}>
            <a className="row" href={`#/orders/${order.orderId}`}>
              <div>
                <strong>{won(order.totalAmount)}</strong>
                <p className="muted">
                  주문 {order.orderId} · {time(order.orderedAt)}
                </p>
              </div>
              <Badge status={order.status} />
            </a>
          </li>
        ))}
      </ul>
      {orders && (orders.hasPrevious || orders.hasNext) && (
        <div className="pages">
          <button disabled={waiting || !orders.hasPrevious} onClick={() => setSearch({ status, page: orders.currentPage - 1 })}>
            이전
          </button>
          {orders.currentPage + 1} / {Math.max(orders.currentPage + 1, orders.totalPages)}
          <button disabled={waiting || !orders.hasNext} onClick={() => setSearch({ status, page: orders.currentPage + 1 })}>
            다음
          </button>
        </div>
      )}
    </>
  );
}

export function MyOrder({ id, memberId }: { id: number; memberId: number }) {
  const params = { header: { 'User-Id': memberId }, path: { orderId: id } };
  const { data: order, error, reload } = useLoad(
    () => call(api.GET('/api/v1/orders/{orderId}', { params })),
    [id, memberId],
  );
  const action = useAction();
  const cancel = () => {
    if (!confirm('주문을 취소할까요?')) return;
    action.run(() => call(api.POST('/api/v1/orders/{orderId}/cancel', { params })).finally(reload));
  };

  return (
    <>
      <Back to="/orders">내 주문</Back>
      <ErrorMessage error={error ?? action.error} />
      {order && (
        <OrderDetail order={order}>
          {order.status === 'ORDERED' && (
            <button className="danger" disabled={action.pending} onClick={cancel}>
              주문 취소
            </button>
          )}
        </OrderDetail>
      )}
    </>
  );
}
