import {
  Alert,
  Button,
  Group,
  NativeSelect,
  Paper,
  Stack,
  Table,
  Text,
  Title,
} from "@mantine/core";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import type { ProductionOrder } from "../production-order/orders";
import { RequestError } from "../../app/http";
import { assembleCell, fetchCells, fetchStackers } from "./cells";
import { fields, StackerPanel } from "./StackerPanel";

export function CellAssembly({ orders }: { orders: ProductionOrder[] }) {
  const [orderNo, setOrderNo] = useState("");
  const cellOrders = orders.filter((order) => order.productType === "CELL");
  return (
    <Paper component="section" p="lg" withBorder aria-labelledby="assembly">
      <Stack>
        <Title order={2} size="h3" id="assembly">
          적층 실적 등록
        </Title>
        {cellOrders.length === 0 ? (
          <Text c="dimmed">등록할 수 있는 셀 생산오더가 없습니다.</Text>
        ) : (
          <AssemblyForm
            key={orderNo}
            orders={cellOrders}
            orderNo={orderNo}
            onSelectOrder={setOrderNo}
          />
        )}
      </Stack>
    </Paper>
  );
}

function AssemblyForm({
  orders,
  orderNo,
  onSelectOrder,
}: {
  orders: ProductionOrder[];
  orderNo: string;
  onSelectOrder: (value: string) => void;
}) {
  const order = orders.find((item) => item.orderNo === orderNo);
  const cache = useQueryClient();
  const key = ["assembled-cells", orderNo];
  const history = useQuery({
    queryKey: key,
    queryFn: () => fetchCells(orderNo),
    enabled: !!order,
    retry: false,
  });
  const [stackerCode, setStackerCode] = useState("");
  const stackers = useQuery({
    queryKey: ["stackers"],
    queryFn: fetchStackers,
    enabled: !!order,
    retry: false,
  });
  const [editing, setEditing] = useState<(typeof fields)[number] | null>(null);
  const registration = useMutation({
    mutationFn: assembleCell,
    retry: false,
    onSuccess: () => cache.invalidateQueries({ queryKey: key }),
    onError: async (error) => {
      if (error instanceof RequestError && error.status === 409) {
        await Promise.all([
          cache.invalidateQueries({ queryKey: key }),
          cache.invalidateQueries({ queryKey: ["stackers"] }),
        ]);
      }
    },
  });
  // 응답이 유실되면 교체 후에도 최초 LOT와 요청 ID로 결과를 확인한다.
  const retry =
    registration.isError &&
    !(
      registration.error instanceof RequestError &&
      registration.error.status < 500
    );
  const materials = stackers.data?.find(
    (stacker) => stacker.code === stackerCode,
  );
  const locked = !!editing || registration.isPending || retry;
  const orderSelector = (
    <NativeSelect
      label="셀 생산오더"
      value={order?.orderNo ?? ""}
      disabled={locked}
      onChange={(event) => onSelectOrder(event.currentTarget.value)}
      data={[
        { value: "", label: "생산오더 선택" },
        ...orders.map((item) => ({
          value: item.orderNo,
          label: item.orderNo + " · " + item.productCode,
        })),
      ]}
    />
  );
  if (!order) return orderSelector;
  const full = (history.data?.length ?? 0) >= order.quantity;
  function register() {
    if (retry) {
      registration.mutate(registration.variables);
      return;
    }
    if (
      !materials?.cathodeLot ||
      !materials.anodeLot ||
      !materials.separatorLot
    )
      return;
    const { cathodeLot, anodeLot, separatorLot } = materials;
    registration.mutate({
      orderNo,
      stackerCode: materials.code,
      requestId: crypto.randomUUID(),
      cathodeLot,
      anodeLot,
      separatorLot,
    });
  }
  return (
    <Stack>
      {orderSelector}
      {stackers.isPending && <Text>장착 상태 조회 중…</Text>}
      {stackers.isError && (
        <Alert color="red">
          장착 상태를 불러오지 못했습니다.{" "}
          <Button variant="subtle" onClick={() => void stackers.refetch()}>
            장착 상태 다시 확인
          </Button>
        </Alert>
      )}
      {stackers.data && (
        <NativeSelect
          label="작업 적층기"
          value={materials?.code ?? ""}
          disabled={locked}
          onChange={(event) => {
            setStackerCode(event.currentTarget.value);
            registration.reset();
          }}
          data={[
            { value: "", label: "적층기 선택" },
            ...stackers.data.map(({ code }) => ({ value: code, label: code })),
          ]}
        />
      )}
      {materials && (
        <StackerPanel
          key={materials.code}
          stacker={materials}
          busy={registration.isPending || retry || stackers.isError}
          editing={editing}
          onEdit={(field) => {
            if (field) registration.reset();
            setEditing(field);
          }}
        />
      )}
      <Group>
        <Button
          onClick={register}
          loading={registration.isPending}
          disabled={
            !retry &&
            (full ||
              !!editing ||
              stackers.isError ||
              !materials ||
              !fields.every(([name]) => materials[name]))
          }
        >
          {retry
            ? "같은 요청 다시 확인"
            : full
              ? "지시 수량 등록 완료"
              : "셀 1개 등록"}
        </Button>
        {registration.isSuccess && (
          <Text role="status">{registration.data.cellId} 등록 완료</Text>
        )}
      </Group>
      {registration.isError && (
        <Alert color="red">
          {retry ? (
            <>
              등록 결과를 확인하지 못했습니다. 같은 요청으로 다시 확인하세요.
              <Text size="sm" mt="xs" style={{ overflowWrap: "anywhere" }}>
                최초 요청 · {registration.variables.stackerCode} · 양극{" "}
                {registration.variables.cathodeLot} · 음극{" "}
                {registration.variables.anodeLot} · 분리막{" "}
                {registration.variables.separatorLot}
              </Text>
              <Text size="sm" mt="xs">
                서버가 계속 응답하지 않으면 확인을 그만둘 수 있습니다. 그만두면
                이 요청으로는 다시 확인할 수 없으니, 다시 불러온 셀 등록 이력에
                이 셀이 있는지 먼저 보고 새로 등록하세요.
              </Text>
              <Button
                mt="xs"
                size="xs"
                variant="default"
                onClick={() => {
                  // 요청 ID를 버린다. 서버에 이미 저장됐을 수 있으므로 이력과 장착 상태를 다시 읽는다.
                  registration.reset();
                  void cache.invalidateQueries({ queryKey: key });
                  void cache.invalidateQueries({ queryKey: ["stackers"] });
                }}
              >
                확인 그만두기
              </Button>
            </>
          ) : (
            registration.error.message
          )}
        </Alert>
      )}
      <Title order={3} size="h5">
        셀 등록 이력
      </Title>
      {history.isPending && <Text>이력 조회 중…</Text>}
      {history.isError && (
        <Alert color="red">
          셀 이력을 불러오지 못했습니다.{" "}
          <Button variant="subtle" onClick={() => void history.refetch()}>
            이력 다시 확인
          </Button>
        </Alert>
      )}
      {history.data && (
        <>
          <Text size="sm">
            등록 {history.data.length}개 / 지시 {order.quantity}개
          </Text>
          {history.data.length > 0 && (
            <Table.ScrollContainer minWidth={650} type="native">
              <Table aria-label="셀 등록 이력">
                <Table.Thead>
                  <Table.Tr>
                    <Table.Th>셀 ID</Table.Th>
                    <Table.Th>적층기</Table.Th>
                    {fields.map(([name, label]) => (
                      <Table.Th key={name}>{label}</Table.Th>
                    ))}
                  </Table.Tr>
                </Table.Thead>
                <Table.Tbody>
                  {history.data.map((cell) => (
                    <Table.Tr key={cell.cellId}>
                      <Table.Td>{cell.cellId}</Table.Td>
                      <Table.Td>{cell.stackerCode}</Table.Td>
                      {fields.map(([name]) => (
                        <Table.Td key={name}>{cell[name]}</Table.Td>
                      ))}
                    </Table.Tr>
                  ))}
                </Table.Tbody>
              </Table>
            </Table.ScrollContainer>
          )}
        </>
      )}
    </Stack>
  );
}
