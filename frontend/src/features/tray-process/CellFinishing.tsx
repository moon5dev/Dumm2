import {
  Alert,
  Button,
  Group,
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
  type CellDetail,
  fetchCell,
  fetchCellSlot,
  recordPackaging,
  recordSealing,
} from "./trays";

/** 적층한 셀 ID를 스캔해 탭 용접·포장과 주액·1차 실링을 차례로 등록한다. */
export function CellFinishing() {
  const [input, setInput] = useState("");
  const [cellId, setCellId] = useState("");
  return (
    <Paper component="section" p="lg" withBorder aria-labelledby="finishing">
      <Stack>
        <Title order={2} size="h3" id="finishing">
          포장·실링
        </Title>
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
        {cellId && <CellSteps key={cellId} cellId={cellId} />}
      </Stack>
    </Paper>
  );
}

function CellSteps({ cellId }: { cellId: string }) {
  const cache = useQueryClient();
  const key = ["cell", cellId];
  const detail = useQuery({
    queryKey: key,
    queryFn: () => fetchCell(cellId),
    retry: false,
  });
  const location = useQuery({
    queryKey: ["cell", cellId, "tray-slot"],
    queryFn: () => fetchCellSlot(cellId),
    retry: false,
  });
  const [film, setFilm] = useState("");
  const [electrolyte, setElectrolyte] = useState("");
  const onSuccess = (data: CellDetail) => cache.setQueryData(key, data);
  const packaging = useMutation({
    mutationFn: () => recordPackaging(cellId, film),
    onSuccess,
  });
  const sealing = useMutation({
    mutationFn: () => recordSealing(cellId, electrolyte),
    onSuccess,
  });
  if (detail.isPending) return <Text>셀 조회 중…</Text>;
  if (detail.isError) return <Alert color="red">{detail.error.message}</Alert>;
  const cell = detail.data;
  const error = packaging.error ?? sealing.error;
  return (
    <Stack>
      <Table aria-label="셀 공정 기록" withTableBorder>
        <Table.Tbody>
          <Table.Tr>
            <Table.Th w={140}>적층</Table.Th>
            <Table.Td>
              {cell.stacking.orderNo} · {cell.stacking.stackerCode}
            </Table.Td>
          </Table.Tr>
          <Table.Tr>
            <Table.Th>파우치 필름 LOT</Table.Th>
            <Table.Td>
              {cell.pouchFilmLot ? (
                cell.pouchFilmLot + " · " + formatTime(cell.packagedAt)
              ) : (
                <Group align="end">
                  <TextInput
                    aria-label="파우치 필름 LOT"
                    placeholder="FILM-A"
                    value={film}
                    onChange={(event) => setFilm(event.currentTarget.value)}
                  />
                  <Button
                    onClick={() => packaging.mutate()}
                    loading={packaging.isPending}
                    disabled={!film.trim()}
                  >
                    포장 등록
                  </Button>
                </Group>
              )}
            </Table.Td>
          </Table.Tr>
          <Table.Tr>
            <Table.Th>전해액 LOT</Table.Th>
            <Table.Td>
              {cell.electrolyteLot ? (
                cell.electrolyteLot + " · " + formatTime(cell.sealedAt)
              ) : (
                <Group align="end">
                  <TextInput
                    aria-label="전해액 LOT"
                    placeholder="EL-A"
                    value={electrolyte}
                    disabled={!cell.pouchFilmLot}
                    onChange={(event) =>
                      setElectrolyte(event.currentTarget.value)
                    }
                  />
                  <Button
                    onClick={() => sealing.mutate()}
                    loading={sealing.isPending}
                    disabled={!cell.pouchFilmLot || !electrolyte.trim()}
                  >
                    실링 등록
                  </Button>
                </Group>
              )}
            </Table.Td>
          </Table.Tr>
          <Table.Tr>
            <Table.Th>트레이 위치</Table.Th>
            <Table.Td>
              {location.data
                ? location.data.trayCode +
                  " " +
                  String(location.data.slotNo) +
                  "번 칸"
                : "-"}
            </Table.Td>
          </Table.Tr>
        </Table.Tbody>
      </Table>
      {error && <Alert color="red">{error.message}</Alert>}
    </Stack>
  );
}
