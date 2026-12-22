import {
  Alert,
  Badge,
  Button,
  Group,
  Paper,
  SimpleGrid,
  Stack,
  Text,
  TextInput,
  Title,
} from "@mantine/core";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { RequestError } from "../../app/http";
import { mountMaterial, type Stacker } from "./cells";

export const fields = [
  ["cathodeLot", "양극 롤 LOT", "CATHODE"],
  ["anodeLot", "음극 롤 LOT", "ANODE"],
  ["separatorLot", "분리막 LOT", "SEPARATOR"],
] as const;

type Field = (typeof fields)[number];

export function StackerPanel({
  stacker,
  busy,
  editing,
  onEdit,
}: {
  stacker: Stacker;
  busy: boolean;
  editing: Field | null;
  onEdit: (field: Field | null) => void;
}) {
  const cache = useQueryClient();
  const [lot, setLot] = useState("");
  const [revision, setRevision] = useState(stacker.revision);
  const mount = useMutation({
    mutationFn: mountMaterial,
    retry: false,
    onSuccess: async () => {
      await cache.invalidateQueries({ queryKey: ["stackers"] });
      onEdit(null);
    },
    onError: async (error) => {
      if (error instanceof RequestError && error.status === 409) {
        await cache.invalidateQueries({ queryKey: ["stackers"] });
      }
    },
  });
  const stale = editing && revision !== stacker.revision;
  return (
    <Stack gap="sm">
      <Group gap="sm">
        <Title order={3} size="h5">
          적층기 {stacker.code}
        </Title>
        <Text size="sm" c="dimmed">
          장착 변경 번호 {stacker.revision}
        </Text>
        {fields.every(([key]) => stacker[key]) ? (
          <Badge variant="light" color="teal">
            장착 완료
          </Badge>
        ) : (
          <Badge variant="light" color="orange">
            장착 대기
          </Badge>
        )}
      </Group>
      <SimpleGrid cols={{ base: 1, sm: 3 }} spacing="sm">
        {fields.map((field) => {
          const [key, label] = field;
          const action = stacker[key] ? "교체" : "장착";
          return (
            <Paper key={key} withBorder p="sm">
              <Text size="sm" c="dimmed">
                {label}
              </Text>
              <Group justify="space-between" gap="xs">
                <Text fw={650} style={{ overflowWrap: "anywhere" }}>
                  {stacker[key] ?? "미장착"}
                </Text>
                <Button
                  size="xs"
                  variant="light"
                  aria-label={label + " " + action}
                  disabled={busy || !!editing}
                  onClick={() => {
                    mount.reset();
                    setLot("");
                    setRevision(stacker.revision);
                    onEdit(field);
                  }}
                >
                  {action}
                </Button>
              </Group>
            </Paper>
          );
        })}
      </SimpleGrid>
      {editing && (
        <form
          onSubmit={(event) => {
            event.preventDefault();
            if (!stale && lot.trim() && !mount.isPending) {
              mount.mutate({
                stackerCode: stacker.code,
                slot: editing[2],
                lot: lot.trim(),
                revision,
              });
            }
          }}
        >
          <Stack gap="xs">
            <Group align="end" gap="xs">
              <TextInput
                autoFocus
                flex={1}
                miw={150}
                label={editing[1]}
                placeholder="라벨 번호 입력"
                required
                maxLength={60}
                value={lot}
                disabled={mount.isPending || !!stale}
                onChange={(event) => setLot(event.currentTarget.value)}
              />
              <Button
                type="submit"
                loading={mount.isPending}
                disabled={
                  !!stale || !lot.trim() || lot.trim() === stacker[editing[0]]
                }
              >
                저장
              </Button>
              <Button
                variant="default"
                disabled={mount.isPending}
                onClick={() => onEdit(null)}
              >
                취소
              </Button>
            </Group>
            {stale && !mount.isPending ? (
              <Alert color="orange">
                장착 상태가 변경됐습니다. 취소 후 현재 LOT를 확인하세요.
              </Alert>
            ) : (
              mount.isError && <Alert color="red">{mount.error.message}</Alert>
            )}
          </Stack>
        </form>
      )}
    </Stack>
  );
}
