// 화면들이 함께 쓰는 API 호출 함수. 실패하면 서버의 Problem Details detail을 메시지로 쓴다.
export class RequestError extends Error {
  constructor(
    message: string,
    readonly status: number,
  ) {
    super(message);
  }
}

async function problem(response: Response, fallback: string) {
  const body = (await response.json().catch(() => null)) as {
    detail?: string;
  } | null;
  return new RequestError(body?.detail ?? fallback, response.status);
}

export async function getJson<T>(url: string, fallback: string): Promise<T> {
  const response = await fetch(url, { signal: AbortSignal.timeout(5000) });
  if (!response.ok) throw await problem(response, fallback);
  return response.json() as Promise<T>;
}

// timeoutMs: LLM 요약처럼 오래 걸리는 요청만 늘린다.
export async function send<T>(
  url: string,
  method: "POST" | "PUT",
  request?: object,
  timeoutMs = 10000,
): Promise<T> {
  const response = await fetch(url, {
    method,
    ...(request && {
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(request),
    }),
    signal: AbortSignal.timeout(timeoutMs),
  });
  if (!response.ok)
    throw await problem(response, "요청을 처리하지 못했습니다.");
  return response.json() as Promise<T>;
}
