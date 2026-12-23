import {
  Alert,
  Button,
  Group,
  List,
  NativeSelect,
  Paper,
  Stack,
  Table,
  Text,
  Title,
} from "@mantine/core";
import { useMutation } from "@tanstack/react-query";
import { useState } from "react";
import { formatTime } from "../../app/format";
import {
  type Breakdown,
  createDefectSummary,
  type DefectReport,
  type Period,
} from "./summaries";

const DAYS = ["7", "14"];

/** 최근 판정 결과를 집계하고, LLM이 그 집계만 보고 쓴 아침 보고용 요약을 함께 보여 준다. */
export function DefectSummary() {
  const [days, setDays] = useState("7");
  const report = useMutation({
    mutationFn: () => createDefectSummary(Number(days)),
  });
  return (
    <Paper component="section" p="lg" withBorder aria-labelledby="defects">
      <Stack>
        <Title order={2} size="h3" id="defects">
          불량 요약
        </Title>
        <Group align="end">
          <NativeSelect
            label="기간"
            value={days}
            onChange={(event) => setDays(event.currentTarget.value)}
            data={DAYS.map((value) => ({ value, label: `최근 ${value}일` }))}
          />
          <Button onClick={() => report.mutate()} loading={report.isPending}>
            요약 만들기
          </Button>
        </Group>
        <Text size="sm" c="dimmed">
          숫자는 MES가 집계하고, 문장은 LLM이 그 숫자만 보고 씁니다. 요약을 표와
          대조해 확인하세요.
        </Text>
        {report.isError && <Alert color="red">{report.error.message}</Alert>}
        {report.data && <Report report={report.data} />}
      </Stack>
    </Paper>
  );
}

function Report({ report }: { report: DefectReport }) {
  const { facts, summary, llm } = report;
  return (
    <Stack>
      {summary ? (
        <Stack gap="xs">
          <Text fw={700}>{summary.headline}</Text>
          <List aria-label="관찰">
            {summary.findings.map((finding) => (
              <List.Item key={finding}>{finding}</List.Item>
            ))}
          </List>
          <Text fw={600} size="sm">
            확인할 일
          </Text>
          <List aria-label="확인할 일">
            {summary.nextChecks.map((check) => (
              <List.Item key={check}>{check}</List.Item>
            ))}
          </List>
        </Stack>
      ) : report.summaryError ? (
        <Alert color="orange">
          요약을 만들지 못했습니다. {report.summaryError} 아래 집계는 MES
          값입니다.
        </Alert>
      ) : (
        <Alert color="gray">
          이 기간에 판정한 셀이 없어 요약하지 않았습니다.
        </Alert>
      )}
      <PeriodTable current={facts.current} previous={facts.previous} />
      {facts.breakdowns.length > 0 && (
        <BreakdownTable rows={facts.breakdowns} />
      )}
      {llm && (
        <Text size="xs" c="dimmed">
          {llm.servedModel}
          {llm.servedModel !== llm.requestedModel &&
            ` (요청 모델 ${llm.requestedModel})`}{" "}
          · 입력 {llm.inputTokens.toLocaleString()} 토큰 · 출력{" "}
          {llm.outputTokens.toLocaleString()} 토큰 ·{" "}
          {(llm.latencyMs / 1000).toFixed(1)}초
        </Text>
      )}
    </Stack>
  );
}

function PeriodTable({
  current,
  previous,
}: {
  current: Period;
  previous: Period;
}) {
  const rows = [
    { label: "이번 기간", period: current },
    { label: "직전 기간", period: previous },
  ];
  return (
    <Table aria-label="기간별 판정" withTableBorder maw={720}>
      <Table.Thead>
        <Table.Tr>
          <Table.Th>기간</Table.Th>
          <Table.Th>판정</Table.Th>
          <Table.Th>A</Table.Th>
          <Table.Th>B</Table.Th>
          <Table.Th>불량</Table.Th>
          <Table.Th>불량률</Table.Th>
        </Table.Tr>
      </Table.Thead>
      <Table.Tbody>
        {rows.map(({ label, period }) => (
          <Table.Tr key={label}>
            <Table.Td>
              {label}
              <Text size="xs" c="dimmed">
                {formatTime(period.start)} ~ {formatTime(period.end)}
              </Text>
            </Table.Td>
            <Table.Td>{period.total}</Table.Td>
            <Table.Td>{period.a}</Table.Td>
            <Table.Td>{period.b}</Table.Td>
            <Table.Td>{period.ng}</Table.Td>
            <Table.Td>{period.ngRate.toFixed(1)}%</Table.Td>
          </Table.Tr>
        ))}
      </Table.Tbody>
    </Table>
  );
}

function BreakdownTable({ rows }: { rows: Breakdown[] }) {
  return (
    <Stack gap="xs">
      <Text fw={600} size="sm">
        이번 기간 자재·설비별 불량률 (차원마다 상위 5개)
      </Text>
      <Table aria-label="자재·설비별 불량률" withTableBorder maw={720}>
        <Table.Thead>
          <Table.Tr>
            <Table.Th>구분</Table.Th>
            <Table.Th>값</Table.Th>
            <Table.Th>판정</Table.Th>
            <Table.Th>불량</Table.Th>
            <Table.Th>불량률</Table.Th>
          </Table.Tr>
        </Table.Thead>
        <Table.Tbody>
          {rows.map((row) => (
            <Table.Tr key={row.dimension + row.value}>
              <Table.Td>{row.dimension}</Table.Td>
              <Table.Td>{row.value}</Table.Td>
              <Table.Td>{row.total}</Table.Td>
              <Table.Td>{row.ng}</Table.Td>
              <Table.Td>{row.ngRate.toFixed(1)}%</Table.Td>
            </Table.Tr>
          ))}
        </Table.Tbody>
      </Table>
    </Stack>
  );
}
