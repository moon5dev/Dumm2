import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import { renderWithTheme } from "../../test/render";
import { Grading } from "./Grading";
import type { CellGrading, GradingRule } from "./gradings";

afterEach(() => vi.unstubAllGlobals());

const RULE: GradingRule = {
  version: 1,
  thresholds: {
    capacityMinA: 60,
    capacityMinB: 59,
    acirMaxA: 0.8,
    acirMaxB: 1,
    selfDischargeMaxA: 0.1,
    selfDischargeMaxB: 0.2,
  },
  createdAt: "2027-01-01T00:00:00Z",
};

function stub(
  grading: (init?: RequestInit) => Response,
  requests: unknown[] = [],
) {
  vi.stubGlobal(
    "fetch",
    vi.fn((path: string, init?: RequestInit) => {
      if (path === "/api/grading-rules/current") return Response.json(RULE);
      if (path !== "/api/cells/CELL-1/grading")
        throw new Error("Unexpected " + path);
      if (typeof init?.body === "string") requests.push(JSON.parse(init.body));
      return grading(init);
    }),
  );
}

async function openCell() {
  const user = userEvent.setup();
  renderWithTheme(
    <QueryClientProvider client={new QueryClient()}>
      <Grading />
    </QueryClientProvider>,
  );
  await user.type(screen.getByLabelText("셀 ID"), "CELL-1");
  await user.click(screen.getByRole("button", { name: "셀 조회" }));
  return user;
}

it("grades a cell from its measurements and explains why it missed A", async () => {
  const requests: unknown[] = [];
  const graded: CellGrading = {
    cellId: "CELL-1",
    grade: "B",
    ruleVersion: 1,
    measurement: {
      capacityAh: 59.5,
      acirMilliohm: 0.75,
      selfDischargeMvPerDay: 0.08,
    },
    reasons: ["용량 59.50 Ah → B (A는 60.00 Ah 이상)"],
    gradedAt: "2027-01-09T12:00:00Z",
  };
  stub(
    (init) =>
      init?.method === "PUT"
        ? Response.json(graded, { status: 201 })
        : Response.json({ detail: "판정하지 않은 셀입니다." }, { status: 404 }),
    requests,
  );
  const user = await openCell();

  expect(
    await screen.findByRole("table", { name: "판정 기준" }),
  ).toHaveTextContent("60.00 Ah 이상");
  await user.type(await screen.findByLabelText("용량 (Ah)"), "59.5");
  await user.type(screen.getByLabelText("내부저항 (mΩ)"), "0.75");
  await user.type(screen.getByLabelText("자가방전 (mV/일)"), "0.08");
  await user.click(screen.getByRole("button", { name: "판정" }));

  expect(await screen.findByText("등급 B")).toBeVisible();
  expect(screen.getByText(/판정 기준 v1 ·/)).toBeVisible();
  expect(screen.getByRole("table", { name: "측정값" })).toHaveTextContent(
    "59.50 Ah",
  );
  expect(
    screen.getByText("용량 59.50 Ah → B (A는 60.00 Ah 이상)"),
  ).toBeVisible();
  expect(requests).toEqual([
    { capacityAh: 59.5, acirMilliohm: 0.75, selfDischargeMvPerDay: 0.08 },
  ]);
});

it("shows an earlier grading with the rule version it used", async () => {
  stub(() =>
    Response.json({
      cellId: "CELL-1",
      grade: "A",
      ruleVersion: 2,
      measurement: {
        capacityAh: 60.2,
        acirMilliohm: 0.75,
        selfDischargeMvPerDay: 0.08,
      },
      reasons: [],
      gradedAt: "2027-01-09T12:00:00Z",
    } satisfies CellGrading),
  );
  await openCell();

  expect(await screen.findByText("등급 A")).toBeVisible();
  expect(screen.getByText(/판정 기준 v2 ·/)).toBeVisible();
  expect(screen.getByText("세 항목 모두 A 기준을 만족합니다.")).toBeVisible();
  expect(screen.queryByRole("button", { name: "판정" })).toBeNull();
});

it("shows why the server rejected the grading", async () => {
  stub((init) =>
    init?.method === "PUT"
      ? Response.json(
          { detail: "에이징을 완료한 트레이의 셀만 판정할 수 있습니다." },
          { status: 409 },
        )
      : Response.json({ detail: "판정하지 않은 셀입니다." }, { status: 404 }),
  );
  const user = await openCell();

  await user.type(await screen.findByLabelText("용량 (Ah)"), "60.2");
  await user.type(screen.getByLabelText("내부저항 (mΩ)"), "0.75");
  await user.type(screen.getByLabelText("자가방전 (mV/일)"), "0.08");
  await user.click(screen.getByRole("button", { name: "판정" }));

  expect(
    await screen.findByText(
      "에이징을 완료한 트레이의 셀만 판정할 수 있습니다.",
    ),
  ).toBeVisible();
});
