from datetime import datetime

from pydantic import BaseModel, ConfigDict, Field
from pydantic.alias_generators import to_camel


class CamelModel(BaseModel):
    """JSON 필드 이름을 백엔드 API와 같은 camelCase로 맞춘다."""

    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True)


def percent(part: int, total: int) -> float:
    return round(part * 100 / total, 1) if total else 0.0


class Period(CamelModel):
    start: datetime
    end: datetime
    total: int
    a: int
    b: int
    ng: int
    b_rate: float
    ng_rate: float


class ItemCount(CamelModel):
    """측정 항목 하나가 A 기준을 못 넘긴 셀 수. 한 셀이 여러 항목에서 걸리면 항목마다 센다."""

    item: str
    b: int
    ng: int


class Breakdown(CamelModel):
    """자재 LOT나 설비 하나로 묶은 판정 결과. 차원마다 불량률이 높은 순서로 몇 개만 남긴다."""

    dimension: str
    value: str
    total: int
    b: int
    ng: int
    ng_rate: float


class DefectFacts(CamelModel):
    current: Period
    previous: Period
    items: list[ItemCount]
    breakdowns: list[Breakdown]


class DefectSummary(CamelModel):
    """LLM이 채우는 요약. 구조화 출력 스키마로도 쓴다."""

    headline: str = Field(description="기간 전체를 한 문장으로 정리한 결론")
    findings: list[str] = Field(description="집계에서 확인한 관찰 3~5개. 각 문장에 근거 숫자를 넣는다.")
    next_checks: list[str] = Field(description="담당자가 다음에 확인할 일 1~3개")


class LlmUsage(CamelModel):
    requested_model: str
    served_model: str
    input_tokens: int
    output_tokens: int
    cache_read_input_tokens: int
    latency_ms: int


class DefectReport(CamelModel):
    """summary가 없으면 판정이 없었거나(summary_error 없음) LLM 호출이 실패한 것이다(summary_error에 이유)."""

    days: int
    facts: DefectFacts
    summary: DefectSummary | None
    summary_error: str | None = None
    llm: LlmUsage | None


class SummaryRequest(CamelModel):
    days: int = Field(default=7, ge=1, le=31)
