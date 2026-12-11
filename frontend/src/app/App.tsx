import { Container, Group, Text } from "@mantine/core";
import { HealthStatus } from "../features/health/HealthStatus";
import { OrderList } from "../features/production-order/OrderList";
import "./app.css";

export function App() {
  return (
    <>
      <header className="app-header">
        <Container size="lg">
          <Group justify="space-between" py="md" gap="sm">
            <Group gap="xs">
              <svg
                width="32"
                height="32"
                viewBox="0 0 32 32"
                aria-hidden="true"
              >
                <path
                  fill="#087f70"
                  d="M2 4h15a12 12 0 0 1 0 24H2l4-7h11a5 5 0 0 0 0-10H6z"
                />
                <path fill="#35c69e" d="M2 13h16l-3 6H2z" />
              </svg>
              <Text fw={750} size="lg">
                Dumm2 Factory
              </Text>
            </Group>
            <HealthStatus />
          </Group>
        </Container>
      </header>
      <Container component="main" size="lg" py="xl">
        <OrderList />
      </Container>
    </>
  );
}
