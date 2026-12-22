// 포장부터 에이징까지 트레이 공정 API의 응답 모양과 호출 함수.
import { getJson, send } from "../../app/http";

const path = encodeURIComponent;

export type CellDetail = {
  stacking: { cellId: string; orderNo: string; stackerCode: string };
  pouchFilmLot: string | null;
  packagedAt: string | null;
  electrolyteLot: string | null;
  sealedAt: string | null;
  traySlot: { trayCode: string; slotNo: number } | null;
};

export function fetchCell(cellId: string) {
  return getJson<CellDetail>(
    "/api/cells/" + path(cellId),
    "셀을 찾을 수 없습니다.",
  );
}

export function recordPackaging(cellId: string, pouchFilmLot: string) {
  return send<CellDetail>("/api/cells/" + path(cellId) + "/packaging", "PUT", {
    pouchFilmLot,
  });
}

export function recordSealing(cellId: string, electrolyteLot: string) {
  return send<CellDetail>("/api/cells/" + path(cellId) + "/sealing", "PUT", {
    electrolyteLot,
  });
}

export type TraySlot = {
  trayCode: string;
  slotNo: number;
  cellId: string | null;
  loadedAt: string | null;
};

export function fetchSlots(trayCode: string) {
  return getJson<TraySlot[]>(
    "/api/trays/" + path(trayCode),
    "트레이를 불러오지 못했습니다.",
  );
}

export function loadCell(trayCode: string, slotNo: number, cellId: string) {
  return send<TraySlot>(
    "/api/trays/" + path(trayCode) + "/slots/" + String(slotNo),
    "PUT",
    { cellId },
  );
}

export type TimedStep = {
  trayCode: string;
  status: "NOT_STARTED" | "IN_PROGRESS" | "READY_TO_COMPLETE" | "COMPLETED";
  startedAt: string | null;
  readyAt: string | null;
  completedAt: string | null;
};

export type TimedStepName = "pre-aging" | "aging";

export function fetchTimedStep(trayCode: string, step: TimedStepName) {
  return getJson<TimedStep>(
    "/api/trays/" + path(trayCode) + "/" + step,
    "진행 상태를 불러오지 못했습니다.",
  );
}

export function changeTimedStep(
  trayCode: string,
  step: TimedStepName,
  action: "start" | "complete",
) {
  return send<TimedStep>(
    "/api/trays/" + path(trayCode) + "/" + step + "/" + action,
    "PUT",
  );
}

export type Formation = {
  trayCode: string;
  status: "NOT_STARTED" | "IN_FORMATION" | "TRACKED_OUT";
  machineCode: string | null;
  positionNo: number | null;
  trackedInAt: string | null;
  trackedOutAt: string | null;
};

export type FormationMachine = {
  code: string;
  positions: { positionNo: number; trayCode: string | null }[];
};

export function fetchFormation(trayCode: string) {
  return getJson<Formation>(
    "/api/trays/" + path(trayCode) + "/formation",
    "화성 상태를 불러오지 못했습니다.",
  );
}

export function fetchFormationMachines() {
  return getJson<FormationMachine[]>(
    "/api/formation-machines",
    "화성기 칸 현황을 불러오지 못했습니다.",
  );
}

export function trackIn(
  trayCode: string,
  machineCode: string,
  positionNo: number,
) {
  return send<Formation>(
    "/api/trays/" + path(trayCode) + "/formation/track-in",
    "PUT",
    { machineCode, positionNo },
  );
}

export function trackOut(trayCode: string) {
  return send<Formation>(
    "/api/trays/" + path(trayCode) + "/formation/track-out",
    "PUT",
  );
}
