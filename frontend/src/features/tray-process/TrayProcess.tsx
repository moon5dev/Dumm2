import {
  Alert,
  Badge,
  Button,
  Group,
  NativeSelect,
  Paper,
  SimpleGrid,
  Stack,
  Text,
  TextInput,
  Title,
} from "@mantine/core";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { formatTime } from "../../app/format";
import {
  changeTimedStep,
  fetchFormation,
  fetchFormationMachines,
  fetchSlots,
  fetchTimedStep,
  type Formation,
  type FormationMachine,
  loadCell,
  type TimedStep,
  type TimedStepName,
  trackIn,
  trackOut,
} from "./trays";

// 공장 설정의 트레이. 트레이 목록 API는 트레이 재사용을 넣을 때 만든다.
const trays = ["TRAY-01", "TRAY-02"];

const stepLabels: Record<TimedStep["status"], string> = {
  NOT_STARTED: "시작 전",
  IN_PROGRESS: "대기 중",
  READY_TO_COMPLETE: "완료 가능",
  COMPLETED: "완료",
};

const formationLabels: Record<Formation["status"], string> = {
  NOT_STARTED: "투입 전",
  IN_FORMATION: "화성 중",
  TRACKED_OUT: "반출 완료",
};

/** 실링한 셀을 트레이에 담고 프리에이징 → 화성 → 에이징을 진행한다. */
export function TrayProcess() {
  const [trayCode, setTrayCode] = useState(trays[0]);
  return (
    <Paper component="section" p="lg" withBorder aria-labelledby="tray">
      <Stack>
        <Title order={2} size="h3" id="tray">
          트레이 공정
        </Title>
        <NativeSelect
          label="트레이"
          w={200}
          value={trayCode}
          onChange={(event) => setTrayCode(event.currentTarget.value)}
          data={trays}
        />
        <TrayWork key={trayCode} trayCode={trayCode} />
      </Stack>
    </Paper>
  );
}

function TrayWork({ trayCode }: { trayCode: string }) {
  const cache = useQueryClient();
  // 대기 중인 단계는 완료 가능 시각이 지나면 화면이 스스로 바뀌도록 주기적으로 다시 읽는다.
  const waiting = (data?: TimedStep) =>
    data?.status === "IN_PROGRESS" ? 10_000 : false;
  const slots = useQuery({
    queryKey: ["tray", trayCode, "slots"],
    queryFn: () => fetchSlots(trayCode),
    retry: false,
  });
  const preAging = useQuery({
    queryKey: ["tray", trayCode, "pre-aging"],
    queryFn: () => fetchTimedStep(trayCode, "pre-aging"),
    retry: false,
    refetchInterval: (query) => waiting(query.state.data),
  });
  const formation = useQuery({
    queryKey: ["tray", trayCode, "formation"],
    queryFn: () => fetchFormation(trayCode),
    retry: false,
  });
  const machines = useQuery({
    queryKey: ["formation-machines"],
    queryFn: fetchFormationMachines,
    retry: false,
  });
  const aging = useQuery({
    queryKey: ["tray", trayCode, "aging"],
    queryFn: () => fetchTimedStep(trayCode, "aging"),
    retry: false,
    refetchInterval: (query) => waiting(query.state.data),
  });
  // 어느 버튼이든 성공·실패 뒤에 트레이 상태를 서버 기준으로 다시 읽는다.
  // 셀 상세에도 트레이 위치가 보이므로 함께 다시 읽는다.
  const action = useMutation({
    mutationFn: (run: () => Promise<unknown>) => run(),
    onSettled: () =>
      Promise.all([
        cache.invalidateQueries({ queryKey: ["tray", trayCode] }),
        cache.invalidateQueries({ queryKey: ["formation-machines"] }),
        cache.invalidateQueries({ queryKey: ["cell"] }),
      ]),
  });
  const run = (request: () => Promise<unknown>) => action.mutate(request);
  const timed = (step: TimedStepName, change: "start" | "complete") => () =>
    run(() => changeTimedStep(trayCode, step, change));

  // 네 조회 중 하나라도 실패하면 "조회 중"에 머물지 않고 이유와 다시 읽기 버튼을 보여 준다.
  const failed = [slots, preAging, formation, aging].find(
    (query) => query.isError,
  );
  if (failed?.error)
    return (
      <Alert color="red">
        {failed.error.message}{" "}
        <Button
          variant="subtle"
          onClick={() =>
            void cache.invalidateQueries({ queryKey: ["tray", trayCode] })
          }
        >
          트레이 상태 다시 확인
        </Button>
      </Alert>
    );
  if (!slots.data || !preAging.data || !formation.data || !aging.data)
    return <Text>트레이 상태 조회 중…</Text>;
  const loadingOpen = preAging.data.status === "NOT_STARTED";
  return (
    <Stack>
      <SlotGrid
        slots={slots.data}
        open={loadingOpen}
        busy={action.isPending}
        onLoad={(slotNo, cellId) =>
          run(() => loadCell(trayCode, slotNo, cellId))
        }
      />
      <SimpleGrid cols={{ base: 1, md: 3 }}>
        <TimedStepCard
          title="프리에이징"
          step={preAging.data}
          canStart={slots.data.some((slot) => slot.cellId)}
          busy={action.isPending}
          onStart={timed("pre-aging", "start")}
          onComplete={timed("pre-aging", "complete")}
        />
        <FormationCard
          formation={formation.data}
          machines={machines.data ?? []}
          machinesError={machines.error?.message}
          onReloadMachines={() => void machines.refetch()}
          canTrackIn={preAging.data.status === "COMPLETED"}
          busy={action.isPending}
          onTrackIn={(machine, position) =>
            run(() => trackIn(trayCode, machine, position))
          }
          onTrackOut={() => run(() => trackOut(trayCode))}
        />
        <TimedStepCard
          title="에이징"
          step={aging.data}
          canStart={formation.data.status === "TRACKED_OUT"}
          busy={action.isPending}
          onStart={timed("aging", "start")}
          onComplete={timed("aging", "complete")}
        />
      </SimpleGrid>
      {action.isError && <Alert color="red">{action.error.message}</Alert>}
    </Stack>
  );
}

function SlotGrid({
  slots,
  open,
  busy,
  onLoad,
}: {
  slots: { slotNo: number; cellId: string | null }[];
  open: boolean;
  busy: boolean;
  onLoad: (slotNo: number, cellId: string) => void;
}) {
  const empty = slots.filter((slot) => !slot.cellId);
  const [cellId, setCellId] = useState("");
  const [slotNo, setSlotNo] = useState("");
  const target = empty.find((slot) => String(slot.slotNo) === slotNo);
  return (
    <Stack gap="xs">
      <Text fw={600}>
        칸 {slots.length - empty.length} / {slots.length}
      </Text>
      <SimpleGrid cols={{ base: 4, sm: 6, md: 8 }} spacing="xs">
        {slots.map((slot) => (
          <Paper
            key={slot.slotNo}
            withBorder
            p={6}
            bg={slot.cellId ? "teal.0" : undefined}
            aria-label={
              String(slot.slotNo) + "번 칸 " + (slot.cellId ?? "빈 칸")
            }
          >
            <Text size="xs" c="dimmed">
              {slot.slotNo}
            </Text>
            <Text size="sm" fw={slot.cellId ? 600 : 400}>
              {slot.cellId ?? "-"}
            </Text>
          </Paper>
        ))}
      </SimpleGrid>
      {open ? (
        <Group align="end">
          <TextInput
            label="담을 셀 ID"
            placeholder="CELL-1"
            value={cellId}
            onChange={(event) => setCellId(event.currentTarget.value)}
          />
          <NativeSelect
            label="트레이 칸"
            value={target ? slotNo : ""}
            onChange={(event) => setSlotNo(event.currentTarget.value)}
            data={[
              { value: "", label: "빈 칸 선택" },
              ...empty.map((slot) => ({
                value: String(slot.slotNo),
                label: String(slot.slotNo) + "번",
              })),
            ]}
          />
          <Button
            loading={busy}
            disabled={!target || !cellId.trim()}
            onClick={() => {
              if (target) onLoad(target.slotNo, cellId.trim());
            }}
          >
            트레이에 담기
          </Button>
        </Group>
      ) : (
        <Text size="sm" c="dimmed">
          프리에이징을 시작한 트레이에는 셀을 더 담을 수 없습니다.
        </Text>
      )}
    </Stack>
  );
}

function TimedStepCard({
  title,
  step,
  canStart,
  busy,
  onStart,
  onComplete,
}: {
  title: string;
  step: TimedStep;
  canStart: boolean;
  busy: boolean;
  onStart: () => void;
  onComplete: () => void;
}) {
  return (
    <Paper withBorder p="md" aria-label={title}>
      <Stack gap="xs">
        <Group justify="space-between">
          <Text fw={700}>{title}</Text>
          <Badge variant="light">{stepLabels[step.status]}</Badge>
        </Group>
        <Text size="sm">시작 {formatTime(step.startedAt)}</Text>
        <Text size="sm">완료 가능 {formatTime(step.readyAt)}</Text>
        <Text size="sm">완료 {formatTime(step.completedAt)}</Text>
        <Group>
          <Button
            size="xs"
            onClick={onStart}
            disabled={busy || !canStart || step.status !== "NOT_STARTED"}
          >
            {title} 시작
          </Button>
          <Button
            size="xs"
            variant="light"
            onClick={onComplete}
            disabled={busy || step.status !== "READY_TO_COMPLETE"}
          >
            {title} 완료
          </Button>
        </Group>
      </Stack>
    </Paper>
  );
}

function FormationCard({
  formation,
  machines,
  machinesError,
  onReloadMachines,
  canTrackIn,
  busy,
  onTrackIn,
  onTrackOut,
}: {
  formation: Formation;
  machines: FormationMachine[];
  machinesError?: string;
  onReloadMachines: () => void;
  canTrackIn: boolean;
  busy: boolean;
  onTrackIn: (machineCode: string, positionNo: number) => void;
  onTrackOut: () => void;
}) {
  const [machineCode, setMachineCode] = useState("");
  const [positionNo, setPositionNo] = useState("");
  const machine = machines.find((item) => item.code === machineCode);
  const free =
    machine?.positions.filter((position) => !position.trayCode) ?? [];
  const position = free.find((item) => String(item.positionNo) === positionNo);
  return (
    <Paper withBorder p="md" aria-label="화성">
      <Stack gap="xs">
        <Group justify="space-between">
          <Text fw={700}>화성</Text>
          <Badge variant="light">{formationLabels[formation.status]}</Badge>
        </Group>
        {formation.status === "NOT_STARTED" ? (
          <>
            {machinesError && (
              <Alert color="red" p="xs">
                {machinesError}{" "}
                <Button
                  size="compact-xs"
                  variant="subtle"
                  onClick={onReloadMachines}
                >
                  다시 확인
                </Button>
              </Alert>
            )}
            <NativeSelect
              label="화성기"
              size="xs"
              value={machineCode}
              disabled={!canTrackIn}
              onChange={(event) => {
                setMachineCode(event.currentTarget.value);
                setPositionNo("");
              }}
              data={[
                { value: "", label: "화성기 선택" },
                ...machines.map((item) => ({
                  value: item.code,
                  label: item.code,
                })),
              ]}
            />
            <NativeSelect
              label="화성기 칸"
              size="xs"
              value={position ? positionNo : ""}
              disabled={!machine}
              onChange={(event) => setPositionNo(event.currentTarget.value)}
              data={[
                { value: "", label: "빈 칸 선택" },
                ...free.map((item) => ({
                  value: String(item.positionNo),
                  label: String(item.positionNo) + "번",
                })),
              ]}
            />
            <Button
              size="xs"
              disabled={busy || !canTrackIn || !machine || !position}
              onClick={() => {
                if (machine && position)
                  onTrackIn(machine.code, position.positionNo);
              }}
            >
              화성기 투입
            </Button>
          </>
        ) : (
          <>
            <Text size="sm">
              {formation.machineCode} {formation.positionNo}번 칸
            </Text>
            <Text size="sm">투입 {formatTime(formation.trackedInAt)}</Text>
            <Text size="sm">반출 {formatTime(formation.trackedOutAt)}</Text>
            <Button
              size="xs"
              variant="light"
              disabled={busy || formation.status !== "IN_FORMATION"}
              onClick={onTrackOut}
            >
              화성기 반출
            </Button>
          </>
        )}
      </Stack>
    </Paper>
  );
}
