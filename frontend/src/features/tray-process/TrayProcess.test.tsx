import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import { renderWithTheme } from "../../test/render";
import { TrayProcess } from "./TrayProcess";
import type { Formation, TimedStep, TraySlot } from "./trays";

afterEach(() => vi.unstubAllGlobals());

const time = "2027-01-01T01:00:00Z";

/** 트레이 하나의 상태를 들고 있는 가짜 서버. 대기 시간은 시작하자마자 지난 것으로 본다. */
function fakeServer() {
  const slots: TraySlot[] = Array.from({ length: 24 }, (_, index) => ({
    trayCode: "TRAY-01",
    slotNo: index + 1,
    cellId: null,
    loadedAt: null,
  }));
  const idle = (): TimedStep => ({
    trayCode: "TRAY-01",
    status: "NOT_STARTED",
    startedAt: null,
    readyAt: null,
    completedAt: null,
  });
  const steps: Record<string, TimedStep> = {
    "pre-aging": idle(),
    aging: idle(),
  };
  let formation: Formation = {
    trayCode: "TRAY-01",
    status: "NOT_STARTED",
    machineCode: null,
    positionNo: null,
    trackedInAt: null,
    trackedOutAt: null,
  };
  const requests: string[] = [];
  const fetch = vi.fn((path: string, init?: RequestInit) => {
    const method = init?.method ?? "GET";
    if (method !== "GET") requests.push(method + " " + path);
    const body =
      typeof init?.body === "string"
        ? (JSON.parse(init.body) as Record<string, unknown>)
        : {};
    const step = /\/api\/trays\/TRAY-01\/(pre-aging|aging)(\/\w+)?$/.exec(path);
    if (path === "/api/trays/TRAY-01") return Response.json(slots);
    if (path === "/api/formation-machines")
      return Response.json([
        {
          code: "FRM-01",
          positions: [1, 2].map((positionNo) => ({
            positionNo,
            trayCode: formation.positionNo === positionNo ? "TRAY-01" : null,
          })),
        },
      ]);
    if (path === "/api/trays/TRAY-01/formation")
      return Response.json(formation);
    if (step && method === "GET") return Response.json(steps[step[1]]);
    if (step?.[2] === "/start") {
      steps[step[1]] = {
        ...steps[step[1]],
        status: "READY_TO_COMPLETE",
        startedAt: time,
        readyAt: time,
      };
      return Response.json(steps[step[1]]);
    }
    if (step?.[2] === "/complete") {
      steps[step[1]] = {
        ...steps[step[1]],
        status: "COMPLETED",
        completedAt: time,
      };
      return Response.json(steps[step[1]]);
    }
    const slot = /\/api\/trays\/TRAY-01\/slots\/(\d+)$/.exec(path);
    if (slot) {
      const target = slots[Number(slot[1]) - 1];
      target.cellId = body.cellId as string;
      target.loadedAt = time;
      return Response.json(target);
    }
    if (path.endsWith("/formation/track-in")) {
      formation = {
        ...formation,
        status: "IN_FORMATION",
        machineCode: body.machineCode as string,
        positionNo: body.positionNo as number,
        trackedInAt: time,
      };
      return Response.json(formation);
    }
    if (path.endsWith("/formation/track-out")) {
      formation = { ...formation, status: "TRACKED_OUT", trackedOutAt: time };
      return Response.json(formation);
    }
    throw new Error("Unexpected request " + method + " " + path);
  });
  return { fetch, requests };
}

function openTray() {
  renderWithTheme(
    <QueryClientProvider client={new QueryClient()}>
      <TrayProcess />
    </QueryClientProvider>,
  );
  return userEvent.setup();
}

it("walks a tray from loading through formation to aging", async () => {
  const server = fakeServer();
  vi.stubGlobal("fetch", server.fetch);
  const user = openTray();

  await user.type(await screen.findByLabelText("담을 셀 ID"), "CELL-1");
  await user.selectOptions(screen.getByLabelText("트레이 칸"), "7");
  await user.click(screen.getByRole("button", { name: "트레이에 담기" }));
  expect(await screen.findByLabelText("7번 칸 CELL-1")).toBeVisible();

  const preAging = within(screen.getByLabelText("프리에이징"));
  await user.click(preAging.getByRole("button", { name: "프리에이징 시작" }));
  await user.click(
    await preAging.findByRole("button", { name: "프리에이징 완료" }),
  );
  expect(await preAging.findByText("완료")).toBeVisible();
  expect(
    screen.getByText(
      "프리에이징을 시작한 트레이에는 셀을 더 담을 수 없습니다.",
    ),
  ).toBeVisible();

  const formation = within(screen.getByLabelText("화성"));
  await user.selectOptions(formation.getByLabelText("화성기"), "FRM-01");
  await user.selectOptions(formation.getByLabelText("화성기 칸"), "2");
  await user.click(formation.getByRole("button", { name: "화성기 투입" }));
  expect(await formation.findByText("FRM-01 2번 칸")).toBeVisible();

  const aging = within(screen.getByLabelText("에이징"));
  expect(aging.getByRole("button", { name: "에이징 시작" })).toBeDisabled();
  await user.click(formation.getByRole("button", { name: "화성기 반출" }));
  await user.click(await aging.findByRole("button", { name: "에이징 시작" }));
  await user.click(await aging.findByRole("button", { name: "에이징 완료" }));
  expect(await aging.findByText("완료")).toBeVisible();

  expect(server.requests).toEqual([
    "PUT /api/trays/TRAY-01/slots/7",
    "PUT /api/trays/TRAY-01/pre-aging/start",
    "PUT /api/trays/TRAY-01/pre-aging/complete",
    "PUT /api/trays/TRAY-01/formation/track-in",
    "PUT /api/trays/TRAY-01/formation/track-out",
    "PUT /api/trays/TRAY-01/aging/start",
    "PUT /api/trays/TRAY-01/aging/complete",
  ]);
});

it("shows why the server rejected a request", async () => {
  const server = fakeServer();
  vi.stubGlobal(
    "fetch",
    vi.fn((path: string, init?: RequestInit) =>
      path.endsWith("/slots/1")
        ? Response.json(
            { detail: "주액·1차 실링 실적을 먼저 등록하세요." },
            { status: 409 },
          )
        : server.fetch(path, init),
    ),
  );
  const user = openTray();

  await user.type(await screen.findByLabelText("담을 셀 ID"), "CELL-2");
  await user.selectOptions(screen.getByLabelText("트레이 칸"), "1");
  await user.click(screen.getByRole("button", { name: "트레이에 담기" }));

  expect(
    await screen.findByText("주액·1차 실링 실적을 먼저 등록하세요."),
  ).toBeVisible();
  expect(screen.getByLabelText("1번 칸 빈 칸")).toBeVisible();
});

it("shows a failed status lookup instead of loading forever and reloads it", async () => {
  const server = fakeServer();
  let agingFails = true;
  vi.stubGlobal(
    "fetch",
    vi.fn((path: string, init?: RequestInit) =>
      path === "/api/trays/TRAY-01/aging" && agingFails
        ? Response.json(
            { detail: "진행 상태를 불러오지 못했습니다." },
            { status: 500 },
          )
        : server.fetch(path, init),
    ),
  );
  const user = openTray();

  expect(
    await screen.findByText("진행 상태를 불러오지 못했습니다."),
  ).toBeVisible();
  agingFails = false;
  await user.click(
    screen.getByRole("button", { name: "트레이 상태 다시 확인" }),
  );

  expect(await screen.findByLabelText("에이징")).toBeVisible();
});

it("says why no formation machine can be chosen", async () => {
  const server = fakeServer();
  vi.stubGlobal(
    "fetch",
    vi.fn((path: string, init?: RequestInit) =>
      path === "/api/formation-machines"
        ? Response.json(
            { detail: "화성기 칸 현황을 불러오지 못했습니다." },
            { status: 500 },
          )
        : server.fetch(path, init),
    ),
  );
  openTray();

  const formation = within(await screen.findByLabelText("화성"));
  expect(
    await formation.findByText("화성기 칸 현황을 불러오지 못했습니다."),
  ).toBeVisible();
  expect(formation.getByRole("button", { name: "다시 확인" })).toBeEnabled();
});
