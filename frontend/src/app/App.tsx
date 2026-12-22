import { Container, Group, Stack, Text } from "@mantine/core";
import { HealthStatus } from "../features/health/HealthStatus";
import { OrderList } from "../features/production-order/OrderList";
import { CellFinishing } from "../features/tray-process/CellFinishing";
import { TrayProcess } from "../features/tray-process/TrayProcess";
import "./app.css";

export function App() {
  return (
    <>
      <header className="app-header">
        <Container size="lg">
          <Group justify="space-between" py="md" gap="sm">
            <Group gap="xs">
              <img src="/dumm2-mark.svg" width="32" height="32" alt="" />
              <Text fw={750} size="lg">
                Dumm2 Factory
              </Text>
            </Group>
            <HealthStatus />
          </Group>
        </Container>
      </header>
      <Container component="main" size="lg" py="xl">
        <Stack gap="xl">
          <OrderList />
          <CellFinishing />
          <TrayProcess />
        </Stack>
      </Container>
    </>
  );
}
