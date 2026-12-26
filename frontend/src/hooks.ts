import { useCallback, useEffect, useRef, useState } from 'react';
import { errorMessage, request } from './api';

interface QueryState<T> {
  data?: T;
  error?: string;
  loading: boolean;
}

export function useQuery<T>(path: string, authorization?: string) {
  const load = useCallback((signal: AbortSignal) => request<T>(path, { authorization, signal }), [path, authorization]);
  return useRemote(load);
}

export function useRemote<T>(load: (signal: AbortSignal) => Promise<T>) {
  const [revision, setRevision] = useState(0);
  const [state, setState] = useState<QueryState<T>>({ loading: true });

  useEffect(() => {
    const controller = new AbortController();
    setState((previous) => ({ data: previous.data, loading: true }));
    load(controller.signal).then(
      (data) => {
        if (!controller.signal.aborted) setState({ data, loading: false });
      },
      (error: unknown) => {
        if (!controller.signal.aborted) {
          setState((previous) => ({ data: previous.data, error: errorMessage(error), loading: false }));
        }
      },
    );
    return () => controller.abort();
  }, [load, revision]);

  function refresh() {
    setState((previous) => ({ data: previous.data, loading: true }));
    setRevision((value) => value + 1);
  }

  return { ...state, refresh };
}

export function useAction() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const active = useRef(false);

  async function run(action: () => Promise<void>, onError?: (error: unknown) => void) {
    if (active.current) return;
    active.current = true;
    setBusy(true);
    setError('');
    try {
      await action();
    } catch (cause) {
      setError(errorMessage(cause));
      onError?.(cause);
    } finally {
      active.current = false;
      setBusy(false);
    }
  }

  return { busy, error, run, clearError: () => setError('') };
}
