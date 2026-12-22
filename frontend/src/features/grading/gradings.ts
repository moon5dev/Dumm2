// 등급 판정 API의 응답 모양과 호출 함수.
import { getJson, RequestError, send } from "../../app/http";

const path = encodeURIComponent;

// 서버는 측정값과 기준값을 숫자로 보낸다. 60.00처럼 자릿수를 맞춰 보여 주는 일은 화면이 한다.
export type Thresholds = {
  capacityMinA: number;
  capacityMinB: number;
  acirMaxA: number;
  acirMaxB: number;
  selfDischargeMaxA: number;
  selfDischargeMaxB: number;
};

export type GradingRule = {
  version: number;
  thresholds: Thresholds;
  createdAt: string;
};

export type Measurement = {
  capacityAh: number;
  acirMilliohm: number;
  selfDischargeMvPerDay: number;
};

export type Grade = "A" | "B" | "NG";

export type CellGrading = {
  cellId: string;
  grade: Grade;
  ruleVersion: number;
  measurement: Measurement;
  reasons: string[];
  gradedAt: string;
};

export const GRADE_LABEL: Record<Grade, string> = {
  A: "A",
  B: "B",
  NG: "불량",
};

export function fetchCurrentRule() {
  return getJson<GradingRule>(
    "/api/grading-rules/current",
    "판정 기준을 불러오지 못했습니다.",
  );
}

// 아직 판정하지 않은 셀은 404이므로 null로 바꾼다.
export async function fetchGrading(cellId: string) {
  try {
    return await getJson<CellGrading>(
      "/api/cells/" + path(cellId) + "/grading",
      "판정 결과를 불러오지 못했습니다.",
    );
  } catch (error) {
    if (error instanceof RequestError && error.status === 404) return null;
    throw error;
  }
}

export function gradeCell(cellId: string, measurement: Measurement) {
  return send<CellGrading>(
    "/api/cells/" + path(cellId) + "/grading",
    "PUT",
    measurement,
  );
}
