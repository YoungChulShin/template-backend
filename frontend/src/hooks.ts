import { type DependencyList, useCallback, useEffect, useRef, useState } from 'react';
import { ApiError } from './api';

const toApiError = (error: unknown) =>
  error instanceof ApiError ? error : new ApiError('CLIENT_ERROR', String(error), null);

/** 요청을 기다리는 동안 다른 화면으로 갔으면 옮기지 않는다. from은 요청을 보낼 때의 location.hash다. */
export function redirect(from: string, to: string) {
  if (location.hash === from) location.hash = to;
}

/** 화면이 아직 열려 있는지. 요청을 기다리는 동안 닫힌 화면의 결과를 버릴 때 쓴다. */
export function useOpen() {
  const open = useRef(false);
  useEffect(() => {
    open.current = true;
    return () => {
      open.current = false;
    };
  }, []);

  return open;
}

export function useHash() {
  const [hash, setHash] = useState(location.hash);
  useEffect(() => {
    const update = () => setHash(location.hash);
    addEventListener('hashchange', update);
    return () => removeEventListener('hashchange', update);
  }, []);

  return hash.replace(/^#/, '') || '/';
}

/** 화면을 열거나 deps가 바뀌면 조회한다. 늦게 도착한 이전 응답은 버린다. */
export function useLoad<T>(load: () => Promise<T>, deps: DependencyList) {
  const [state, setState] = useState<{ data?: T; error?: ApiError }>({});
  const [version, setVersion] = useState(0);
  useEffect(() => {
    let stale = false;
    load().then(
      (data) => !stale && setState({ data }),
      (error) => !stale && setState({ error: toApiError(error) }),
    );
    return () => {
      stale = true;
    };
  }, [...deps, version]);

  return { ...state, reload: useCallback(() => setVersion((v) => v + 1), []) };
}

type Slice<T> = { content: T[]; hasNext: boolean };

/** 마지막으로 받은 항목 다음부터 이어서 조회한다. filter가 바뀌면 처음부터 다시 조회한다. */
export function useSlice<T>(load: (last?: T) => Promise<Slice<T>>, filter = '') {
  const [state, setState] = useState<Slice<T> & { filter: string }>();
  const first = useLoad(async () => ({ filter, ...(await load()) }), [filter]);
  useEffect(() => setState(first.data), [first.data]);
  const next = useAction();
  const shown = useRef(filter);
  shown.current = filter;
  const current = state?.filter === filter ? state : undefined;

  return {
    items: current?.content ?? [],
    loaded: current !== undefined,
    hasNext: current?.hasNext ?? false,
    error: first.error ?? next.error,
    pending: next.pending,
    reload: first.reload,
    loadMore: () =>
      next.run(async () => {
        const { content, hasNext } = await load(current?.content.at(-1));
        setState((now) => (now?.filter === filter ? { filter, content: [...now.content, ...content], hasNext } : now));
      }),
    /** 목록에서 바로 처리한 항목을 다시 조회하지 않고 바꾸거나(항목) 뺀다(null). */
    change: (replace: (item: T) => T | null) => {
      // 처리하는 동안 filter를 바꿨으면 지금 목록을 다시 조회한다.
      if (shown.current !== filter) return first.reload();
      setState((now) => now && { ...now, content: now.content.flatMap((item) => replace(item) ?? []) });
    },
  };
}

/** 버튼을 눌러 실행하는 요청. 처리하는 동안 pending이 true다. */
export function useAction() {
  const [state, setState] = useState<{ pending: boolean; error?: ApiError }>({ pending: false });

  return {
    ...state,
    run: async (action: () => Promise<unknown>) => {
      setState({ pending: true });
      try {
        await action();
        setState({ pending: false });
      } catch (error) {
        setState({ pending: false, error: toApiError(error) });
      }
    },
  };
}
