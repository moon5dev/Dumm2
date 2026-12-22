import {
  Alert,
  Badge,
  Button,
  Group,
  List,
  Paper,
  Stack,
  Table,
  Text,
  TextInput,
  Title,
} from "@mantine/core";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { formatTime } from "../../app/format";
import {
  type CellGrading,
  fetchCurrentRule,
  fetchGrading,
  GRADE_LABEL,
  gradeCell,
} from "./gradings";

const GRADE_COLOR = { A: "teal", B: "yellow", NG: "red" } as const;

/** 에이징을 마친 셀의 측정값을 넣어 A·B·불량을 판정한다. 판정 기준은 보여 주기만 하고 등록은 API로 한다. */
export function Grading() {
  const [input, setInput] = useState("");
  const [cellId, setCellId] = useState("");
  return (
    <Paper component="section" p="lg" withBorder aria-labelledby="grading">
      <Stack>
        <Title order={2} size="h3" id="grading">
          등급 판정
        </Title>
        <CurrentRule />
        <form
          onSubmit={(event) => {
            event.preventDefault();
            setCellId(input.trim());
          }}
        >
          <Group align="end">
            <TextInput
              label="셀 ID"
              placeholder="CELL-1"
              value={input}
              onChange={(event) => setInput(event.currentTarget.value)}
            />
            <Button type="submit" variant="light" disabled={!input.trim()}>
              셀 조회
            </Button>
          </Group>
        </form>
        {cellId && <CellGradingPanel key={cellId} cellId={cellId} />}
      </Stack>
    </Paper>
  );
}

function CurrentRule() {
  const rule = useQuery({
    queryKey: ["grading-rule", "current"],
    queryFn: fetchCurrentRule,
  });
  if (rule.isPending) return <Text>판정 기준 조회 중…</Text>;
  if (rule.isError) return <Alert color="red">{rule.error.message}</Alert>;
  const { version, thresholds: t } = rule.data;
  return (
    <Stack gap="xs">
      <Text fw={700}>판정 기준 v{version}</Text>
      <Table aria-label="판정 기준" withTableBorder maw={560}>
        <Table.Thead>
          <Table.Tr>
            <Table.Th>항목</Table.Th>
            <Table.Th>A</Table.Th>
            <Table.Th>B</Table.Th>
          </Table.Tr>
        </Table.Thead>
        <Table.Tbody>
          <Table.Tr>
            <Table.Td>용량</Table.Td>
            <Table.Td>{ah(t.capacityMinA)} 이상</Table.Td>
            <Table.Td>{ah(t.capacityMinB)} 이상</Table.Td>
          </Table.Tr>
          <Table.Tr>
            <Table.Td>내부저항</Table.Td>
            <Table.Td>{milliohm(t.acirMaxA)} 이하</Table.Td>
            <Table.Td>{milliohm(t.acirMaxB)} 이하</Table.Td>
          </Table.Tr>
          <Table.Tr>
            <Table.Td>자가방전</Table.Td>
            <Table.Td>{mvPerDay(t.selfDischargeMaxA)} 이하</Table.Td>
            <Table.Td>{mvPerDay(t.selfDischargeMaxB)} 이하</Table.Td>
          </Table.Tr>
        </Table.Tbody>
      </Table>
      <Text size="sm" c="dimmed">
        세 항목 중 가장 나쁜 등급이 셀의 등급입니다. B 기준을 벗어나면
        불량입니다.
      </Text>
    </Stack>
  );
}

function CellGradingPanel({ cellId }: { cellId: string }) {
  const cache = useQueryClient();
  const key = ["cell", cellId, "grading"];
  const grading = useQuery({
    queryKey: key,
    queryFn: () => fetchGrading(cellId),
    retry: false,
  });
  const [capacity, setCapacity] = useState("");
  const [acir, setAcir] = useState("");
  const [selfDischarge, setSelfDischarge] = useState("");
  const submit = useMutation({
    mutationFn: () =>
      gradeCell(cellId, {
        capacityAh: Number(capacity),
        acirMilliohm: Number(acir),
        selfDischargeMvPerDay: Number(selfDischarge),
      }),
    onSuccess: (data) => cache.setQueryData(key, data),
  });
  if (grading.isPending) return <Text>판정 결과 조회 중…</Text>;
  if (grading.isError)
    return <Alert color="red">{grading.error.message}</Alert>;
  if (grading.data) return <GradingResult grading={grading.data} />;
  const filled = [capacity, acir, selfDischarge].every((value) => value.trim());
  return (
    <Stack>
      <form
        onSubmit={(event) => {
          event.preventDefault();
          submit.mutate();
        }}
      >
        <Group align="end">
          <TextInput
            label="용량 (Ah)"
            placeholder="60.20"
            inputMode="decimal"
            value={capacity}
            onChange={(event) => setCapacity(event.currentTarget.value)}
          />
          <TextInput
            label="내부저항 (mΩ)"
            placeholder="0.750"
            inputMode="decimal"
            value={acir}
            onChange={(event) => setAcir(event.currentTarget.value)}
          />
          <TextInput
            label="자가방전 (mV/일)"
            placeholder="0.080"
            inputMode="decimal"
            value={selfDischarge}
            onChange={(event) => setSelfDischarge(event.currentTarget.value)}
          />
          <Button type="submit" loading={submit.isPending} disabled={!filled}>
            판정
          </Button>
        </Group>
      </form>
      {submit.error && <Alert color="red">{submit.error.message}</Alert>}
    </Stack>
  );
}

function GradingResult({ grading }: { grading: CellGrading }) {
  const { measurement: m } = grading;
  return (
    <Stack gap="sm">
      <Group gap="sm">
        <Badge size="lg" color={GRADE_COLOR[grading.grade]}>
          등급 {GRADE_LABEL[grading.grade]}
        </Badge>
        <Text size="sm">
          판정 기준 v{grading.ruleVersion} · {formatTime(grading.gradedAt)}
        </Text>
      </Group>
      <Table aria-label="측정값" withTableBorder maw={560}>
        <Table.Tbody>
          <Table.Tr>
            <Table.Th w={140}>용량</Table.Th>
            <Table.Td>{ah(m.capacityAh)}</Table.Td>
          </Table.Tr>
          <Table.Tr>
            <Table.Th>내부저항</Table.Th>
            <Table.Td>{milliohm(m.acirMilliohm)}</Table.Td>
          </Table.Tr>
          <Table.Tr>
            <Table.Th>자가방전</Table.Th>
            <Table.Td>{mvPerDay(m.selfDischargeMvPerDay)}</Table.Td>
          </Table.Tr>
        </Table.Tbody>
      </Table>
      {grading.reasons.length === 0 ? (
        <Text size="sm">세 항목 모두 A 기준을 만족합니다.</Text>
      ) : (
        <List size="sm" aria-label="A가 되지 못한 이유">
          {grading.reasons.map((reason) => (
            <List.Item key={reason}>{reason}</List.Item>
          ))}
        </List>
      )}
    </Stack>
  );
}

function ah(value: number) {
  return value.toFixed(2) + " Ah";
}

function milliohm(value: number) {
  return value.toFixed(3) + " mΩ";
}

function mvPerDay(value: number) {
  return value.toFixed(3) + " mV/일";
}
