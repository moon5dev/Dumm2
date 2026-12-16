import {
  Alert,
  Badge,
  Button,
  Group,
  Paper,
  Stack,
  Table,
  Text,
  Title,
} from "@mantine/core";
import { useQuery } from "@tanstack/react-query";
import { fetchProductionOrders } from "./orders";
import { CellAssembly } from "../cell-assembly/CellAssembly";

// 수신 시각을 한국 시간으로 보여 준다. 예: 2026. 12. 8. 오후 9:02:24
const receivedAtFormat = new Intl.DateTimeFormat("ko-KR", {
  dateStyle: "medium",
  timeStyle: "medium",
  timeZone: "Asia/Seoul",
});

export function OrderList() {
  const { data, isError, isFetching, refetch } = useQuery({
    queryKey: ["production-orders"],
    queryFn: fetchProductionOrders,
    retry: false,
  });

  return (
    <Stack component="section" aria-labelledby="orders" gap="lg">
      <Group justify="space-between" gap="xs">
        <Group gap="sm">
          <Title order={1} size="h2" id="orders">
            생산오더
          </Title>
          {data && (
            <Badge size="lg" variant="light">
              {data.length.toLocaleString("ko-KR")}건
            </Badge>
          )}
        </Group>
        <Button
          onClick={() => void refetch()}
          loading={isFetching}
          leftSection={
            <svg
              width="16"
              height="16"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="2"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <path d="M20 11a8 8 0 1 0-2 6M20 4v7h-7" />
            </svg>
          }
        >
          {isFetching ? "조회 중…" : "새로고침"}
        </Button>
      </Group>
      {isError && (
        <Alert color={data ? "orange" : "red"}>
          {data
            ? "새로고침에 실패했습니다. 마지막 조회 결과를 표시합니다."
            : "생산오더를 불러오지 못했습니다."}
        </Alert>
      )}
      {data && (
        <Paper withBorder className="orders-panel">
          {data.length === 0 ? (
            <Text ta="center" c="dimmed" py="xl">
              받은 생산오더가 없습니다.
            </Text>
          ) : (
            <Table.ScrollContainer minWidth={720} type="native">
              <Table
                aria-labelledby="orders"
                horizontalSpacing="lg"
                verticalSpacing="md"
                highlightOnHover
              >
                <Table.Thead>
                  <Table.Tr>
                    <Table.Th>오더번호</Table.Th>
                    <Table.Th>제품</Table.Th>
                    <Table.Th ta="right">수량</Table.Th>
                    <Table.Th>납기</Table.Th>
                    <Table.Th>수신 시각 (한국)</Table.Th>
                  </Table.Tr>
                </Table.Thead>
                <Table.Tbody>
                  {data.map((order) => (
                    <Table.Tr key={order.orderNo}>
                      <Table.Td fw={650}>{order.orderNo}</Table.Td>
                      <Table.Td>{order.productCode}</Table.Td>
                      <Table.Td ta="right">
                        {order.quantity.toLocaleString("ko-KR")}
                      </Table.Td>
                      <Table.Td>{order.dueDate}</Table.Td>
                      <Table.Td>
                        {receivedAtFormat.format(new Date(order.receivedAt))}
                      </Table.Td>
                    </Table.Tr>
                  ))}
                </Table.Tbody>
              </Table>
            </Table.ScrollContainer>
          )}
        </Paper>
      )}
      {data && <CellAssembly orders={data} />}
    </Stack>
  );
}
