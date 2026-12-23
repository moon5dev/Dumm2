import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import type { ProductionOrder } from "../production-order/orders";
import { renderWithTheme } from "../../test/render";
import { CellAssembly } from "./CellAssembly";
import type { Cell, Stacker } from "./cells";

afterEach(() => vi.unstubAllGlobals());

const order: ProductionOrder = {
  orderNo: "PO-DEMO",
  productCode: "D2-P60",
  productType: "CELL",
  quantity: 2,
  dueDate: "2027-01-01",
  receivedAt: "2026-12-01T00:00:00Z",
};
const loaded: Stacker = {
  code: "STK-01",
  revision: 3,
  cathodeLot: "POS-A",
  anodeLot: "NEG-B",
  separatorLot: "SEP-C",
};

async function openAssembly() {
  const user = userEvent.setup();
  renderWithTheme(
    <QueryClientProvider client={new QueryClient()}>
      <CellAssembly orders={[order]} />
    </QueryClientProvider>,
  );
  await user.selectOptions(screen.getByLabelText("셀 생산오더"), order.orderNo);
  await user.selectOptions(
    await screen.findByLabelText("작업 적층기"),
    "STK-01",
  );
  await screen.findByText("적층기 STK-01");
  return user;
}

it("offers only cell orders for stacking", () => {
  const moduleOrder: ProductionOrder = {
    ...order,
    orderNo: "PO-MODULE",
    productCode: "D2-M12",
    productType: "MODULE",
  };
  renderWithTheme(
    <QueryClientProvider client={new QueryClient()}>
      <CellAssembly orders={[moduleOrder]} />
    </QueryClientProvider>,
  );
  expect(
    screen.getByText("등록할 수 있는 셀 생산오더가 없습니다."),
  ).toBeInTheDocument();
});

it("blocks incomplete loading and keeps the first cell's LOT after a roll change", async () => {
  let stacker: Stacker = { ...loaded, cathodeLot: null, revision: 2 };
  const history: Cell[] = [];
  const mounts: unknown[] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn((path: string, init?: RequestInit) => {
      if (path === "/api/stackers")
        return Promise.resolve(Response.json([stacker]));
      if (path === "/api/cells?orderNo=PO-DEMO")
        return Promise.resolve(Response.json(history));
      if (typeof init?.body !== "string") throw new Error("Expected JSON");
      const mount = /^\/api\/stackers\/STK-01\/materials\/(\w+)$/.exec(path);
      if (mount && init.method === "PUT") {
        const request = JSON.parse(init.body) as { lot: string };
        mounts.push({ slot: mount[1], ...request });
        stacker = {
          ...stacker,
          cathodeLot: request.lot,
          revision: stacker.revision + 1,
        };
        return Promise.resolve(Response.json(stacker));
      }
      if (path === "/api/cells" && init.method === "POST") {
        const request = JSON.parse(init.body) as Cell;
        history.unshift({
          ...request,
          cellId: "CELL-" + String(history.length + 1),
        });
        return Promise.resolve(Response.json(history[0], { status: 201 }));
      }
      throw new Error("Unexpected request " + path);
    }),
  );
  const user = await openAssembly();
  const register = screen.getByRole("button", { name: "셀 1개 등록" });
  expect(register).toBeDisabled();
  for (const [action, lot, id, revision] of [
    ["장착", "POS-A", "CELL-1", "3"],
    ["교체", "POS-B", "CELL-2", "4"],
  ]) {
    await user.click(
      screen.getByRole("button", { name: "양극 롤 LOT " + action }),
    );
    await user.type(screen.getByRole("textbox", { name: /양극 롤 LOT/ }), lot);
    expect(register).toBeDisabled();
    await user.click(screen.getByRole("button", { name: "저장" }));
    await screen.findByText(lot);
    expect(screen.getByText("장착 변경 번호 " + revision)).toBeVisible();
    await user.click(register);
    await screen.findByText(id + " 등록 완료");
    expect(screen.getByText("장착 변경 번호 " + revision)).toBeVisible();
  }
  expect(mounts).toEqual([
    { slot: "CATHODE", lot: "POS-A", revision: 2 },
    { slot: "CATHODE", lot: "POS-B", revision: 3 },
  ]);
  const rows = within(screen.getByRole("table", { name: "셀 등록 이력" }));
  expect(
    rows.getByRole("row", { name: /CELL-1 STK-01 POS-A NEG-B SEP-C/ }),
  ).toBeVisible();
  expect(
    rows.getByRole("row", { name: /CELL-2 STK-01 POS-B NEG-B SEP-C/ }),
  ).toBeVisible();
  expect(
    screen.getByRole("button", { name: "지시 수량 등록 완료" }),
  ).toBeDisabled();
});

it("keeps the selected stacker and its LOTs when retrying a lost response", async () => {
  const requests: string[] = [];
  const second = { ...loaded, code: "STK-02", cathodeLot: "POS-X" };
  const saved = {
    ...second,
    stackerCode: second.code,
    cellId: "CELL-17",
    orderNo: order.orderNo,
  };
  vi.stubGlobal(
    "fetch",
    vi.fn((path: string, init?: RequestInit) => {
      if (path === "/api/stackers")
        return Promise.resolve(Response.json([loaded, second]));
      if (path === "/api/cells?orderNo=PO-DEMO")
        return Promise.resolve(Response.json(requests.length ? [saved] : []));
      if (path === "/api/cells" && typeof init?.body === "string") {
        requests.push(init.body);
        if (requests.length === 1)
          return Promise.reject(new TypeError("connection lost"));
        return Promise.resolve(Response.json(saved));
      }
      throw new Error("Unexpected request " + path);
    }),
  );
  const user = await openAssembly();
  const selector = screen.getByLabelText("작업 적층기");
  await user.selectOptions(selector, "STK-02");
  expect(screen.getByText("POS-X")).toBeVisible();
  expect(screen.queryByText("POS-A")).not.toBeInTheDocument();
  await user.click(screen.getByRole("button", { name: "셀 1개 등록" }));
  expect(await screen.findByRole("alert")).toHaveTextContent(
    "최초 요청 · STK-02 · 양극 POS-X · 음극 NEG-B · 분리막 SEP-C",
  );
  expect(screen.getByLabelText("셀 생산오더")).toBeDisabled();
  expect(selector).toBeDisabled();
  await user.click(
    await screen.findByRole("button", { name: "같은 요청 다시 확인" }),
  );
  await screen.findByRole("row", { name: /CELL-17 STK-02 POS-X NEG-B SEP-C/ });
  expect(screen.getByLabelText("셀 생산오더")).toBeEnabled();
  expect(screen.getByText("등록 1개 / 지시 2개")).toBeVisible();
  expect(requests).toHaveLength(2);
  expect(requests[1]).toBe(requests[0]);
  const request = JSON.parse(requests[0]) as { requestId: string };
  expect(request.requestId).toBeTruthy();
  expect(request).toMatchObject({
    orderNo: order.orderNo,
    stackerCode: "STK-02",
    cathodeLot: "POS-X",
  });
});

it("can stop retrying and reloads the history to show what was saved", async () => {
  let saved = false;
  const cell = {
    ...loaded,
    stackerCode: loaded.code,
    cellId: "CELL-9",
    orderNo: order.orderNo,
  };
  vi.stubGlobal(
    "fetch",
    vi.fn((path: string, init?: RequestInit) => {
      if (path === "/api/stackers")
        return Promise.resolve(Response.json([loaded]));
      if (path === "/api/cells?orderNo=PO-DEMO")
        return Promise.resolve(Response.json(saved ? [cell] : []));
      if (path === "/api/cells" && init?.method === "POST") {
        // 서버는 저장했지만 응답이 오지 않았다.
        saved = true;
        return Promise.reject(new TypeError("connection lost"));
      }
      throw new Error("Unexpected request " + path);
    }),
  );
  const user = await openAssembly();
  await user.click(screen.getByRole("button", { name: "셀 1개 등록" }));
  await screen.findByRole("button", { name: "같은 요청 다시 확인" });

  await user.click(screen.getByRole("button", { name: "확인 그만두기" }));

  await screen.findByRole("row", { name: /CELL-9 STK-01 POS-A NEG-B SEP-C/ });
  expect(screen.getByLabelText("셀 생산오더")).toBeEnabled();
  expect(screen.getByLabelText("작업 적층기")).toBeEnabled();
  expect(screen.getByRole("button", { name: "셀 1개 등록" })).toBeEnabled();
  expect(screen.queryByRole("alert")).not.toBeInTheDocument();
});

it("reloads the current LOT after a conflict and uses a new ID for the corrected submission", async () => {
  const requests: { requestId: string; cathodeLot: string }[] = [];
  const changed = { ...loaded, revision: 4, cathodeLot: "POS-B" };
  const saved = {
    ...changed,
    stackerCode: changed.code,
    cellId: "CELL-2",
    orderNo: order.orderNo,
  };
  vi.stubGlobal(
    "fetch",
    vi.fn((path: string, init?: RequestInit) => {
      if (path === "/api/stackers")
        return Promise.resolve(
          Response.json([requests.length ? changed : loaded]),
        );
      if (path === "/api/cells?orderNo=PO-DEMO")
        return Promise.resolve(
          Response.json(requests.length === 2 ? [saved] : []),
        );
      if (path === "/api/cells" && typeof init?.body === "string") {
        requests.push(JSON.parse(init.body) as (typeof requests)[number]);
        if (requests.length === 1)
          return Promise.resolve(
            Response.json({ detail: "자재가 교체됐습니다." }, { status: 409 }),
          );
        return Promise.resolve(Response.json(saved, { status: 201 }));
      }
      throw new Error("Unexpected request " + path);
    }),
  );
  const user = await openAssembly();
  const register = screen.getByRole("button", { name: "셀 1개 등록" });
  await user.click(register);
  expect(await screen.findByRole("alert")).toHaveTextContent(
    "자재가 교체됐습니다.",
  );
  expect(screen.getByText("POS-B")).toBeVisible();
  expect(screen.getByText("등록 0개 / 지시 2개")).toBeVisible();
  await user.click(register);
  await screen.findByText("CELL-2 등록 완료");
  expect(requests.map((request) => request.cathodeLot)).toEqual([
    "POS-A",
    "POS-B",
  ]);
  expect(requests[1].requestId).not.toBe(requests[0].requestId);
});
