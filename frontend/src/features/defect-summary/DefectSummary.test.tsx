import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import { renderWithTheme } from "../../test/render";
import { DefectSummary } from "./DefectSummary";
import type { DefectReport, Period } from "./summaries";

afterEach(() => vi.unstubAllGlobals());

const PERIOD: Period = {
  start: "2026-12-16T00:00:00Z",
  end: "2026-12-23T00:00:00Z",
  total: 336,
  a: 185,
  b: 92,
  ng: 59,
  bRate: 27.4,
  ngRate: 17.6,
};

const REPORT: DefectReport = {
  days: 14,
  summaryError: null,
  facts: {
    current: PERIOD,
    previous: { ...PERIOD, b: 55, ng: 0, ngRate: 0 },
    items: [{ item: "자가방전", b: 40, ng: 59 }],
    breakdowns: [
      {
        dimension: "분리막 LOT",
        value: "SEP-B01",
        total: 144,
        b: 70,
        ng: 59,
        ngRate: 41,
      },
    ],
  },
  summary: {
    headline: "불량률이 0%에서 17.6%로 올랐다.",
    findings: ["불량 59건이 모두 자가방전이다."],
    nextChecks: ["SEP-B01 입고 검사 기록을 확인한다."],
  },
  llm: {
    requestedModel: "claude-opus-5-5",
    servedModel: "claude-opus-5-5",
    inputTokens: 1500,
    outputTokens: 320,
    cacheReadInputTokens: 0,
    latencyMs: 8400,
  },
};

function stub(respond: () => Response, requests: unknown[] = []) {
  vi.stubGlobal(
    "fetch",
    vi.fn((path: string, init?: RequestInit) => {
      if (path !== "/agent/defect-summaries")
        throw new Error("Unexpected " + path);
      requests.push(JSON.parse(init?.body as string));
      return respond();
    }),
  );
}

async function requestSummary(days?: string) {
  const user = userEvent.setup();
  renderWithTheme(
    <QueryClientProvider client={new QueryClient()}>
      <DefectSummary />
    </QueryClientProvider>,
  );
  if (days) await user.selectOptions(screen.getByLabelText("기간"), days);
  await user.click(screen.getByRole("button", { name: "요약 만들기" }));
}

it("shows the LLM summary next to the numbers it was based on", async () => {
  const requests: unknown[] = [];
  stub(() => Response.json(REPORT), requests);

  await requestSummary("14");

  expect(
    await screen.findByText("불량률이 0%에서 17.6%로 올랐다."),
  ).toBeInTheDocument();
  expect(requests).toEqual([{ days: 14 }]);
  expect(
    within(screen.getByRole("list", { name: "확인할 일" })).getByText(
      "SEP-B01 입고 검사 기록을 확인한다.",
    ),
  ).toBeInTheDocument();
  const periods = screen.getByRole("table", { name: "기간별 판정" });
  expect(within(periods).getByText("17.6%")).toBeInTheDocument();
  const breakdown = screen.getByRole("table", { name: "자재·설비별 불량률" });
  expect(within(breakdown).getByText("SEP-B01")).toBeInTheDocument();
  expect(
    screen.getByText(/입력 1,500 토큰 · 출력 320 토큰 · 8\.4초/),
  ).toBeInTheDocument();
});

it("says so when nothing was graded instead of showing an empty summary", async () => {
  const empty = { ...PERIOD, total: 0, a: 0, b: 0, ng: 0, ngRate: 0 };
  stub(() =>
    Response.json({
      ...REPORT,
      facts: { current: empty, previous: empty, items: [], breakdowns: [] },
      summary: null,
      llm: null,
    }),
  );

  await requestSummary();

  expect(
    await screen.findByText("이 기간에 판정한 셀이 없어 요약하지 않았습니다."),
  ).toBeInTheDocument();
  expect(screen.queryByRole("table", { name: "자재·설비별 불량률" })).toBe(
    null,
  );
});

it("keeps the numbers when the LLM call fails", async () => {
  stub(() =>
    Response.json({
      ...REPORT,
      summary: null,
      llm: null,
      summaryError: "LLM 인증 정보가 없습니다. ANTHROPIC_API_KEY를 설정하세요.",
    }),
  );

  await requestSummary();

  expect(
    await screen.findByText(
      /LLM 인증 정보가 없습니다\. ANTHROPIC_API_KEY를 설정하세요\./,
    ),
  ).toBeInTheDocument();
  expect(
    within(screen.getByRole("table", { name: "자재·설비별 불량률" })).getByText(
      "SEP-B01",
    ),
  ).toBeInTheDocument();
});

it("shows the server's reason when the request is rejected", async () => {
  stub(() =>
    Response.json(
      {
        status: 400,
        detail: "요청 형식이 올바르지 않습니다. 기간은 1~31일이어야 합니다.",
      },
      { status: 400 },
    ),
  );

  await requestSummary();

  expect(
    await screen.findByText(
      "요청 형식이 올바르지 않습니다. 기간은 1~31일이어야 합니다.",
    ),
  ).toBeInTheDocument();
});
