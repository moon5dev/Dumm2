import { Badge, Button, Group, Text } from "@mantine/core";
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
  const [health, setHealth] = useState<HealthView | null>(null);

  useEffect(() => {
    let active = true;
    void checkHealth().then((result) => {
      if (active) setHealth(result);
    });
    return () => {
      active = false;
    };
  }, []);

  function refresh() {
    setHealth(null);
    void checkHealth().then(setHealth);
  }

  return (
    <Group component="section" aria-label="시스템 상태" gap="xs">
      <Group gap="xs" role="status">
        {health === null ? (
          <Text size="sm">확인 중…</Text>
        ) : (
          <>
            <Badge
              variant="dot"
              size="lg"
              color={health.server === "UP" ? "teal" : "red"}
            >
              서버: {SERVER_LABEL[health.server]}
            </Badge>
            <Badge
              variant="dot"
              size="lg"
              color={
                health.database === "UP"
                  ? "teal"
                  : health.database === "DOWN"
                    ? "red"
                    : "gray"
              }
            >
              DB: {DATABASE_LABEL[health.database]}
            </Badge>
          </>
        )}
      </Group>
      <Button
        variant="subtle"
        color="dark"
        size="xs"
        onClick={refresh}
        disabled={health === null}
      >
        다시 확인
      </Button>
    </Group>
  );
}
