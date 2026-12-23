import { Container, Group, Tabs, Text } from "@mantine/core";
import { useState } from "react";
import { DefectSummary } from "../features/defect-summary/DefectSummary";
import { Grading } from "../features/grading/Grading";
import { HealthStatus } from "../features/health/HealthStatus";
import { OrderList } from "../features/production-order/OrderList";
import { CellFinishing } from "../features/tray-process/CellFinishing";
import { TrayProcess } from "../features/tray-process/TrayProcess";
import "./app.css";

// 메뉴는 화면 구성일 뿐 권한·설정 데이터가 아니므로 코드에 둔다.
const TABS = [
  { value: "orders", label: "생산오더·적층" },
  { value: "finishing", label: "포장·실링" },
  { value: "tray", label: "트레이 공정" },
  { value: "grading", label: "등급 판정" },
  { value: "defects", label: "불량 요약" },
] as const;

type TabValue = (typeof TABS)[number]["value"];

function tabFromHash(): TabValue {
  const hash = window.location.hash.slice(1);
  return TABS.find((tab) => tab.value === hash)?.value ?? "orders";
}

export function App() {
  const [tab, setTab] = useState(tabFromHash);

  function select(value: string | null) {
    const next = TABS.find((candidate) => candidate.value === value);
    if (!next) return;
    setTab(next.value);
    // 새로고침해도 보던 탭을 연다. 탭 이동을 뒤로 가기 기록에는 쌓지 않는다.
    window.history.replaceState(null, "", `#${next.value}`);
  }

  // 숨긴 탭도 그대로 둔다(keepMounted 기본값). 탭을 오가도 입력한 셀 ID가 남는다.
  return (
    <Tabs value={tab} onChange={select}>
      <header className="app-header">
        <Container size="lg">
          <Group justify="space-between" pt="md" pb="sm" gap="sm">
            <Group gap="xs">
              <img src="/dumm2-mark.svg" width="32" height="32" alt="" />
              <Text fw={750} size="lg">
                Dumm2 Factory
              </Text>
            </Group>
            <HealthStatus />
          </Group>
          <Tabs.List className="app-tabs" aria-label="공정 메뉴">
            {TABS.map(({ value, label }) => (
              <Tabs.Tab key={value} value={value}>
                {label}
              </Tabs.Tab>
            ))}
          </Tabs.List>
        </Container>
      </header>
      <Container component="main" size="lg" py="xl">
        <Tabs.Panel value="orders">
          <OrderList />
        </Tabs.Panel>
        <Tabs.Panel value="finishing">
          <CellFinishing />
        </Tabs.Panel>
        <Tabs.Panel value="tray">
          <TrayProcess />
        </Tabs.Panel>
        <Tabs.Panel value="grading">
          <Grading />
        </Tabs.Panel>
        <Tabs.Panel value="defects">
          <DefectSummary />
        </Tabs.Panel>
      </Container>
    </Tabs>
  );
}
