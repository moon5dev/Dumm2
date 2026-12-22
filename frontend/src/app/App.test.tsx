import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { renderWithTheme } from "../test/render";
import { App } from "./App";

const LISTS = [
  "/api/production-orders",
  "/api/formation-machines",
  "/api/trays/TRAY-01/slots",
];

beforeEach(() => {
  vi.stubGlobal(
    "fetch",
    vi.fn((path: string) => {
      if (path === "/actuator/health")
        return Response.json({
          status: "UP",
          components: { db: { status: "UP" } },
        });
      if (LISTS.includes(path)) return Response.json([]);
      return Response.json({ detail: "없음" }, { status: 404 });
    }),
  );
});

afterEach(() => {
  vi.unstubAllGlobals();
  window.history.replaceState(null, "", "/");
});

function renderApp() {
  renderWithTheme(
    <QueryClientProvider client={new QueryClient()}>
      <App />
    </QueryClientProvider>,
  );
}

it("opens the order tab first and switches tabs from the header", async () => {
  const user = userEvent.setup();
  renderApp();

  expect(screen.getByRole("tab", { name: "생산오더·적층" })).toHaveAttribute(
    "aria-selected",
    "true",
  );
  // 숨긴 탭의 내용은 접근성 트리에서 빠진다.
  expect(screen.queryByRole("heading", { name: "트레이 공정" })).toBeNull();

  await user.click(screen.getByRole("tab", { name: "트레이 공정" }));

  expect(screen.getByRole("heading", { name: "트레이 공정" })).toBeVisible();
  expect(window.location.hash).toBe("#tray");
});

it("opens the tab named in the address", () => {
  window.history.replaceState(null, "", "/#finishing");
  renderApp();

  expect(screen.getByRole("tab", { name: "포장·실링" })).toHaveAttribute(
    "aria-selected",
    "true",
  );
  expect(screen.getByRole("heading", { name: "포장·실링" })).toBeVisible();
});
