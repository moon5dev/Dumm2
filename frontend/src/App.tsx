import { HealthStatus } from "./HealthStatus";
import { OrderList } from "./OrderList";
import "./app.css";

export function App() {
  return (
    <main>
      <h1>Dumm2 Factory</h1>
      <OrderList />
      <HealthStatus />
    </main>
  );
}
