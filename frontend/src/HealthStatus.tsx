import { useEffect, useState } from "react";
import { checkHealth, type HealthView } from "./health";

const SERVER_LABEL: Record<HealthView["server"], string> = {
  UP: "정상",
  UNREACHABLE: "응답 없음",
};

const DATABASE_LABEL: Record<HealthView["database"], string> = {
  UP: "정상",
  DOWN: "연결 안 됨",
  UNKNOWN: "알 수 없음",
};

export function HealthStatus() {
  // null이면 아직 확인 중이다.
  const [health, setHealth] = useState<HealthView | null>(null);

  // 화면이 처음 뜰 때 한 번 확인한다. health가 처음부터 null이라 "확인 중…"은 이미 보인다.
  // checkHealth는 실패해도 reject하지 않고 결과로 돌려주므로, 남는 Promise는 void로 버린다.
  useEffect(() => {
    void checkHealth().then(setHealth);
  }, []);

  function refresh() {
    setHealth(null);
    void checkHealth().then(setHealth);
  }

  return (
    <section>
      <h2>시스템 상태</h2>
      {health === null ? (
        <p>확인 중…</p>
      ) : (
        <ul>
          <li>서버: {SERVER_LABEL[health.server]}</li>
          <li>DB: {DATABASE_LABEL[health.database]}</li>
        </ul>
      )}
      {/* 확인 중에 또 누르면 요청이 겹쳐서, 늦게 온 (더 오래된) 응답이 화면을 덮을 수 있다. */}
      <button type="button" onClick={refresh} disabled={health === null}>
        다시 확인
      </button>
    </section>
  );
}
