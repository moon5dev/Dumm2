import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import { renderWithTheme } from "../../test/render";
import { CellFinishing } from "./CellFinishing";
import type { CellDetail } from "./trays";

afterEach(() => vi.unstubAllGlobals());

it("records packaging and then sealing for a scanned cell", async () => {
  let cell: CellDetail = {
    stacking: { cellId: "CELL-1", orderNo: "PO-DEMO", stackerCode: "STK-01" },
    pouchFilmLot: null,
    packagedAt: null,
    electrolyteLot: null,
    sealedAt: null,
  };
  const requests: unknown[] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn((path: string, init?: RequestInit) => {
      if (path === "/api/cells/CELL-1" && !init?.method)
        return Response.json(cell);
      if (path === "/api/cells/CELL-1/tray-slot")
        return Response.json({ detail: "없음" }, { status: 404 });
      if (typeof init?.body !== "string") throw new Error("Expected JSON");
      const request = JSON.parse(init.body) as Record<string, string>;
      requests.push(request);
      if (path === "/api/cells/CELL-1/packaging") {
        cell = {
          ...cell,
          pouchFilmLot: request.pouchFilmLot,
          packagedAt: "2027-01-01T01:00:00Z",
        };
        return Response.json(cell);
      }
      if (path === "/api/cells/CELL-1/sealing") {
        cell = {
          ...cell,
          electrolyteLot: request.electrolyteLot,
          sealedAt: "2027-01-01T01:10:00Z",
        };
        return Response.json(cell);
      }
      throw new Error("Unexpected request " + path);
    }),
  );
  const user = userEvent.setup();
  renderWithTheme(
    <QueryClientProvider client={new QueryClient()}>
      <CellFinishing />
    </QueryClientProvider>,
  );

  await user.type(screen.getByLabelText("셀 ID"), "CELL-1");
  await user.click(screen.getByRole("button", { name: "셀 조회" }));
  expect(await screen.findByText("PO-DEMO · STK-01")).toBeVisible();
  expect(screen.getByRole("button", { name: "실링 등록" })).toBeDisabled();

  await user.type(screen.getByLabelText("파우치 필름 LOT"), "FILM-A");
  await user.click(screen.getByRole("button", { name: "포장 등록" }));
  await user.type(await screen.findByLabelText("전해액 LOT"), "EL-A");
  await user.click(screen.getByRole("button", { name: "실링 등록" }));

  expect(await screen.findByText(/^EL-A · /)).toBeVisible();
  expect(screen.getByText(/^FILM-A · /)).toBeVisible();
  expect(requests).toEqual([
    { pouchFilmLot: "FILM-A" },
    { electrolyteLot: "EL-A" },
  ]);
});

it("shows the tray slot a sealed cell was loaded into", async () => {
  const cell: CellDetail = {
    stacking: { cellId: "CELL-7", orderNo: "PO-DEMO", stackerCode: "STK-01" },
    pouchFilmLot: "FILM-A",
    packagedAt: "2027-01-01T01:00:00Z",
    electrolyteLot: "EL-A",
    sealedAt: "2027-01-01T01:10:00Z",
  };
  vi.stubGlobal(
    "fetch",
    vi.fn((path: string) => {
      if (path === "/api/cells/CELL-7") return Response.json(cell);
      if (path === "/api/cells/CELL-7/tray-slot")
        return Response.json({
          trayCode: "TRAY-01",
          slotNo: 7,
          cellId: "CELL-7",
          loadedAt: "2027-01-01T01:20:00Z",
        });
      throw new Error("Unexpected request " + path);
    }),
  );
  const user = userEvent.setup();
  renderWithTheme(
    <QueryClientProvider client={new QueryClient()}>
      <CellFinishing />
    </QueryClientProvider>,
  );

  await user.type(screen.getByLabelText("셀 ID"), "CELL-7");
  await user.click(screen.getByRole("button", { name: "셀 조회" }));

  expect(await screen.findByText("TRAY-01 7번 칸")).toBeVisible();
});
