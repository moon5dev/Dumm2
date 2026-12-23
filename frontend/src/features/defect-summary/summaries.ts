// 불량 요약 API(Agent 서비스)의 응답 모양과 호출 함수.
import { send } from "../../app/http";

export type Period = {
  start: string;
  end: string;
  total: number;
  a: number;
  b: number;
  ng: number;
  bRate: number;
  ngRate: number;
};

export type Breakdown = {
  dimension: string;
  value: string;
  total: number;
  b: number;
  ng: number;
  ngRate: number;
};

export type DefectReport = {
  days: number;
  facts: {
    current: Period;
    previous: Period;
    items: { item: string; b: number; ng: number }[];
    breakdowns: Breakdown[];
  };
  // 판정한 셀이 없으면 LLM을 부르지 않아 summary와 llm이 null이다.
  // LLM 호출이 실패하면 summary만 null이고 summaryError에 이유가 온다. 집계는 그대로 온다.
  summaryError: string | null;
  summary: {
    headline: string;
    findings: string[];
    nextChecks: string[];
  } | null;
  llm: {
    requestedModel: string;
    servedModel: string;
    inputTokens: number;
    outputTokens: number;
    cacheReadInputTokens: number;
    latencyMs: number;
  } | null;
};

export function createDefectSummary(days: number) {
  // 서버(nginx)는 120초까지 기다린다. 화면은 그보다 조금 짧게 끊는다.
  return send<DefectReport>(
    "/agent/defect-summaries",
    "POST",
    { days },
    110_000,
  );
}
