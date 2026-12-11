export type HealthView = {
  server: "UP" | "UNREACHABLE";
  database: "UP" | "DOWN" | "UNKNOWN";
};

// Spring Boot Actuator의 /actuator/health 응답 중 화면에 필요한 부분
type HealthResponse = {
  status: string;
  components?: Record<string, { status: string }>;
};

export async function checkHealth(): Promise<HealthView> {
  try {
    const response = await fetch("/actuator/health", {
      signal: AbortSignal.timeout(5000),
    });
    // DB가 죽으면 서버는 503과 함께 JSON을 돌려준다. 서버는 살아 있다는 뜻이다.
    const body = (await response.json()) as HealthResponse;
    return {
      server: "UP",
      database: body.components?.db?.status === "UP" ? "UP" : "DOWN",
    };
  } catch {
    // 연결 실패, 5초 초과, 또는 nginx가 돌려준 502 HTML(JSON이 아니라 파싱 실패)
    return { server: "UNREACHABLE", database: "UNKNOWN" };
  }
}
