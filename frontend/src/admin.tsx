import { type FormEvent, useState } from 'react';
import { api, call, type OrderStatus, type Product, type SaleStatus } from './api';
import { redirect, useAction, useLoad, useSlice } from './hooks';
import { Back, Badge, ErrorMessage, More, ORDER_STATUS, OrderDetail, SALE_STATUS, Tabs, time, won } from './ui';

/** 운영자가 다음에 할 일. 배송 완료나 취소된 주문은 할 일이 없다. */
const NEXT: Partial<Record<OrderStatus, { label: string; to: OrderStatus; run: (orderId: number) => Promise<unknown> }>> = {
  ORDERED: {
    label: '발송하기',
    to: 'SHIPPING',
    run: (orderId) => call(api.POST('/api/v1/admin/orders/{orderId}/ship', { params: { path: { orderId } } })),
  },
  SHIPPING: {
    label: '배송 완료 처리',
    to: 'DELIVERED',
    run: (orderId) => call(api.POST('/api/v1/admin/orders/{orderId}/deliver', { params: { path: { orderId } } })),
  },
};

export function AdminOrders() {
  const [status, setStatus] = useState<OrderStatus | undefined>('ORDERED');
  const orders = useSlice(
    (last?: { orderId: number; memberId: number; status: OrderStatus; totalAmount: number; orderedAt: string }) =>
      call(api.GET('/api/v1/admin/orders', { params: { query: { status, lastOrderId: last?.orderId } } })),
    status,
  );
  const action = useAction();
  const [done, setDone] = useState('');
  const proceed = (orderId: number, next: NonNullable<(typeof NEXT)[OrderStatus]>) =>
    action.run(async () => {
      await next.run(orderId);
      setDone(`주문 ${orderId}: ${ORDER_STATUS[next.to]}(으)로 바꿨습니다.`);
      // 상태로 거른 목록이면 더는 해당하지 않으므로 뺀다.
      orders.change((order) => (order.orderId !== orderId ? order : status ? null : { ...order, status: next.to }));
    });

  return (
    <>
      <h1>주문 관리</h1>
      <Tabs labels={ORDER_STATUS} value={status} onChange={setStatus} />
      <ErrorMessage error={orders.error ?? action.error} />
      <p className="muted" role="status">
        {done}
      </p>
      {orders.loaded && !orders.items.length && <p className="empty">주문이 없습니다.</p>}
      <ul className="list">
        {orders.items.map((order) => {
          const next = NEXT[order.status];
          return (
            <li key={order.orderId} className="row">
              <a className="grow" href={`#/admin/orders/${order.orderId}`}>
                <strong>주문 {order.orderId}</strong>
                <p className="muted">
                  회원 {order.memberId} · {time(order.orderedAt)}
                </p>
              </a>
              <span className="amount">{won(order.totalAmount)}</span>
              <Badge status={order.status} />
              <span className="next">
                {next && (
                  <button disabled={action.pending} onClick={() => proceed(order.orderId, next)}>
                    {next.label}
                  </button>
                )}
              </span>
            </li>
          );
        })}
      </ul>
      <More list={orders} />
    </>
  );
}

export function AdminOrder({ id }: { id: number }) {
  const { data: order, error, reload } = useLoad(
    () => call(api.GET('/api/v1/admin/orders/{orderId}', { params: { path: { orderId: id } } })),
    [id],
  );
  const action = useAction();
  const next = order && NEXT[order.status];

  return (
    <>
      <Back to="/admin/orders">주문 관리</Back>
      <ErrorMessage error={error ?? action.error} />
      {order && (
        <OrderDetail order={order}>
          {next && (
            <button
              className="primary"
              disabled={action.pending}
              onClick={() => action.run(() => next.run(id).finally(reload))}
            >
              {next.label}
            </button>
          )}
        </OrderDetail>
      )}
    </>
  );
}

/** 자바스크립트 숫자로 소수 둘째 자리까지 정확히 다룰 수 있는 범위. API는 더 큰 값도 받는다. */
const MAX_PRICE = 9_999_999_999_999.99;

function ProductFields({ product }: { product?: Product }) {
  return (
    <>
      <label>
        이름
        <input name="name" required defaultValue={product?.name} />
      </label>
      <label>
        가격(원)
        <input name="price" type="number" min={0} max={MAX_PRICE} step={0.01} required defaultValue={product?.price} />
      </label>
    </>
  );
}

const info = (form: FormData) => ({ name: String(form.get('name')), price: Number(form.get('price')) });

export function AdminProducts() {
  const [saleStatus, setSaleStatus] = useState<SaleStatus>();
  const products = useSlice(
    (last?: Product) =>
      call(api.GET('/api/v1/products', { params: { query: { saleStatus, lastProductId: last?.id } } })),
    saleStatus,
  );

  return (
    <>
      <div className="row">
        <h1>상품 관리</h1>
        <a className="button primary" href="#/admin/products/new">
          상품 등록
        </a>
      </div>
      <Tabs labels={SALE_STATUS} value={saleStatus} onChange={setSaleStatus} />
      <ErrorMessage error={products.error} />
      {products.loaded && !products.items.length && <p className="empty">상품이 없습니다.</p>}
      <ul className="list">
        {products.items.map((product) => (
          <li key={product.id}>
            <a className="row" href={`#/admin/products/${product.id}`}>
              <div className="grow">
                <strong>{product.name}</strong>
                <p className="muted">
                  상품 {product.id} · 재고 {product.stockQuantity.toLocaleString('ko-KR')}개
                </p>
              </div>
              <span className="amount">{won(product.price)}</span>
              <Badge status={product.saleStatus} />
            </a>
          </li>
        ))}
      </ul>
      <More list={products} />
    </>
  );
}

export function NewProduct() {
  const action = useAction();
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const from = location.hash;
    action.run(async () => {
      const { id } = await call(
        api.POST('/api/v1/admin/products', { body: { ...info(form), stockQuantity: Number(form.get('stockQuantity')) } }),
      );
      redirect(from, `/admin/products/${id}`);
    });
  };

  return (
    <>
      <Back to="/admin/products">상품 관리</Back>
      <section className="panel">
        <h1>상품 등록</h1>
        <form onSubmit={submit}>
          <ProductFields />
          <label>
            재고(개)
            <input name="stockQuantity" type="number" min={0} required />
          </label>
          <button className="primary" disabled={action.pending}>
            등록하기
          </button>
        </form>
        <ErrorMessage error={action.error} />
      </section>
    </>
  );
}

export function AdminProduct({ id }: { id: number }) {
  const params = { path: { productId: id } };
  const { data: product, error, reload } = useLoad(
    () => call(api.GET('/api/v1/products/{productId}', { params })),
    [id],
  );
  const action = useAction();
  const change = (request: () => Promise<unknown>) => action.run(() => request().then(reload));
  const update = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const body = info(new FormData(event.currentTarget));
    change(() => call(api.PATCH('/api/v1/admin/products/{productId}', { params, body })));
  };
  const toggleSale = () =>
    change(() =>
      product?.saleStatus === 'ON_SALE'
        ? call(api.POST('/api/v1/admin/products/{productId}/stop-sale', { params }))
        : call(api.POST('/api/v1/admin/products/{productId}/resume-sale', { params })),
    );
  const remove = () => {
    if (!confirm('상품을 삭제할까요? 되살릴 수 없습니다.')) return;
    const from = location.hash;
    action.run(async () => {
      await call(api.DELETE('/api/v1/admin/products/{productId}', { params }));
      redirect(from, '/admin/products');
    });
  };

  return (
    <>
      <Back to="/admin/products">상품 관리</Back>
      <ErrorMessage error={error ?? action.error} />
      {product && (
        <section className="panel">
          <div className="row">
            <div>
              <h1>{product.name}</h1>
              <p className="muted">
                상품 {id} · 재고 {product.stockQuantity.toLocaleString('ko-KR')}개
              </p>
            </div>
            <Badge status={product.saleStatus} />
          </div>
          <form key={`${product.name}/${product.price}`} onSubmit={update}>
            <ProductFields product={product} />
            <button className="primary" disabled={action.pending}>
              저장하기
            </button>
          </form>
          <div className="row">
            <button disabled={action.pending} onClick={toggleSale}>
              {product.saleStatus === 'ON_SALE' ? '판매 중지' : '판매 재개'}
            </button>
            <button className="danger" disabled={action.pending} onClick={remove}>
              상품 삭제
            </button>
          </div>
        </section>
      )}
    </>
  );
}
