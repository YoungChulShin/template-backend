import createClient from 'openapi-fetch';
import type { components, paths as CommercePaths } from './api/commerce';
import type { paths as MemberPaths } from './api/member';

export type Product = components['schemas']['Product'];
export type SaleStatus = components['schemas']['SaleStatus'];
export type Order = components['schemas']['Order'];
export type OrderStatus = components['schemas']['OrderStatus'];

export const api = createClient<MemberPaths & CommercePaths>();

export class ApiError extends Error {
  constructor(
    readonly code: string,
    message: string,
    readonly traceId: string | null,
  ) {
    super(message);
  }
}

// 돌려줄 결과가 없는 API는 생성된 타입에 data가 없다.
type Result<T> = { data?: { success: true; data?: T }; error?: unknown; response: Response };

/** 공통 응답에서 data를 꺼낸다. 실패하면 응답의 오류 코드와 메시지를 담은 ApiError를 던진다. */
export async function call<T>(request: Promise<Result<T>>): Promise<T> {
  let result: Result<T>;
  try {
    result = await request;
  } catch {
    throw new ApiError('NETWORK_ERROR', '서버에 연결할 수 없습니다.', null);
  }
  if (result.data) return result.data.data as T;

  const { error } = (result.error ?? {}) as Partial<components['schemas']['ErrorResponse']>;
  throw new ApiError(
    error?.code ?? `HTTP_${result.response.status}`,
    error?.message ?? '서버가 응답하지 않습니다. 백엔드가 실행 중인지 확인해 주세요.',
    result.response.headers.get('Trace-Id'),
  );
}
