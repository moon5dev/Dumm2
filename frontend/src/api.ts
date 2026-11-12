import { useCallback, useEffect, useState } from 'react';

type CsrfToken = { headerName: string; token: string };

export function errorMessage(error: unknown) {
  return error instanceof Error ? error.message : '요청 중 오류가 발생했습니다.';
}

async function request(path: string, options?: RequestInit): Promise<Response> {
  const response = await fetch(path, { credentials: 'same-origin', ...options });
  if (!response.ok) {
    const problem = (await response.json().catch(() => null)) as { detail?: string } | null;
    const fallback: Record<number, string> = {
      400: '입력값을 확인해 주세요.',
      401: '로그인 정보를 확인해 주세요.',
      403: '이 작업을 수행할 권한이 없습니다.',
      404: '요청한 데이터를 찾을 수 없습니다.',
      413: '요청 크기가 허용 범위를 넘었습니다.',
    };
    throw new Error(problem?.detail ?? fallback[response.status] ?? '요청에 실패했습니다.');
  }
  return response;
}

export async function api<T>(path: string, options?: RequestInit): Promise<T> {
  const response = await request(path, options);
  return (await response.json()) as T;
}

export async function write(path: string, options: RequestInit): Promise<Response> {
  const csrf = await api<CsrfToken>('/api/csrf');
  const headers = new Headers(options.headers);
  headers.set(csrf.headerName, csrf.token);
  return request(path, { ...options, headers });
}

export function useQuery<T>(path: string) {
  const [revision, setRevision] = useState(0);
  const [result, setResult] = useState<{
    path: string;
    revision: number;
    data?: T;
    error?: string;
  }>();
  useEffect(() => {
    const controller = new AbortController();
    api<T>(path, { signal: controller.signal })
      .then((data) => {
        if (!controller.signal.aborted) setResult({ path, revision, data });
      })
      .catch((error: unknown) => {
        if (!controller.signal.aborted) setResult({ path, revision, error: errorMessage(error) });
      });
    return () => controller.abort();
  }, [path, revision]);
  const refresh = useCallback(() => setRevision((current) => current + 1), []);
  return {
    data: result?.data,
    error: result?.error,
    pending: result?.path !== path || result.revision !== revision,
    refresh,
  };
}
