"""집계 결과를 Claude에 넘겨 담당자용 요약을 받는다."""

import time
from dataclasses import dataclass

import anthropic
import pydantic

from .models import DefectFacts, DefectSummary, LlmUsage

MODEL = "claude-opus-5-5"
# 요약은 깊은 추론이 필요 없지만, Opus 5.5의 기본값(medium)에 기대지 않고 의도를 적어 둔다.
EFFORT = "medium"
# 정책상 거절되면 서버가 Anthropic이 정한 대체 모델로 같은 요청을 다시 돌린다.
FALLBACK_BETA = "server-side-fallback-2026-07-01"
# 응답을 DefectSummary JSON으로 제한한다(구조화 출력). SDK가 pydantic 스키마를 API가 받는 형태로 바꿔 준다.
OUTPUT_FORMAT = {"type": "json_schema", "schema": anthropic.transform_schema(DefectSummary)}

SYSTEM_PROMPT = """\
너는 배터리 셀 공장 품질 담당자의 아침 보고를 돕는다. 사용자가 주는 판정 집계(JSON)만 근거로 쓴다.

- 집계에 없는 숫자, LOT, 설비, 원인을 만들지 않는다. 비율은 집계에 있는 값을 그대로 쓴다.
- 이번 기간(current)과 직전 기간(previous)을 비교해 달라진 점을 먼저 쓴다.
- 특정 LOT나 설비에서 불량률이 높아도 원인으로 단정하지 않는다. 관찰로 쓰고, 원인 확인은 다음에 확인할 일로 둔다.
- 한국어로, 보고서처럼 짧은 문장으로 쓴다."""


class SummaryError(Exception):
    """요약을 받지 못했을 때. kind는 HTTP 상태와 llm_call.error_type을 정하는 데 쓴다."""

    def __init__(self, kind: str, message: str, usage: LlmUsage | None = None, request_id: str | None = None):
        super().__init__(message)
        self.kind = kind
        self.message = message
        self.usage = usage
        self.request_id = request_id


@dataclass(frozen=True)
class SummaryResult:
    summary: DefectSummary
    usage: LlmUsage
    request_id: str | None


class Summarizer:
    def __init__(self, client: anthropic.Anthropic):
        self.client = client

    def summarize(self, facts: DefectFacts, days: int) -> SummaryResult:
        started = time.monotonic()
        try:
            # SDK의 parse()는 거절·잘림 응답에서도 먼저 JSON 검증 오류를 낸다.
            # 사용량을 기록하려면 응답을 먼저 받아 stop_reason을 본 뒤 직접 검증한다.
            response = self.client.beta.messages.create(
                model=MODEL,
                max_tokens=16000,
                betas=[FALLBACK_BETA],
                fallbacks="default",
                output_config={"effort": EFFORT, "format": OUTPUT_FORMAT},
                system=SYSTEM_PROMPT,
                messages=[{"role": "user", "content": _user_message(facts, days)}],
            )
        except anthropic.AuthenticationError as e:
            raise SummaryError("AUTHENTICATION", "LLM 인증 정보가 올바르지 않습니다.", request_id=e.request_id) from e
        except anthropic.RateLimitError as e:
            raise SummaryError("RATE_LIMITED", "LLM 호출 한도를 넘었습니다. 잠시 뒤 다시 시도하세요.") from e
        except anthropic.APIStatusError as e:
            raise SummaryError("API_ERROR", "LLM 서비스가 요청을 처리하지 못했습니다.", request_id=e.request_id) from e
        except anthropic.APIConnectionError as e:
            raise SummaryError("CONNECTION", "LLM 서비스에 연결하지 못했습니다.") from e
        except TypeError as e:
            # SDK는 키도 로그인 정보도 찾지 못하면 요청을 보내기 전에 TypeError를 낸다.
            if "authentication method" not in str(e):
                raise
            raise SummaryError("NO_CREDENTIALS", "LLM 인증 정보가 없습니다. ANTHROPIC_API_KEY를 설정하세요.") from e
        latency_ms = round((time.monotonic() - started) * 1000)

        usage = LlmUsage(
            requested_model=MODEL,
            served_model=response.model,
            input_tokens=response.usage.input_tokens,
            output_tokens=response.usage.output_tokens,
            cache_read_input_tokens=response.usage.cache_read_input_tokens or 0,
            latency_ms=latency_ms,
        )
        request_id = response._request_id
        if response.stop_reason == "refusal":
            raise SummaryError("REFUSED", "LLM이 요약을 거절했습니다.", usage, request_id)
        if response.stop_reason == "max_tokens":
            raise SummaryError("INCOMPLETE", "LLM 응답이 중간에 끊겼습니다.", usage, request_id)
        text = next((block.text for block in response.content if block.type == "text"), "")
        try:
            summary = DefectSummary.model_validate_json(text)
        except pydantic.ValidationError as e:
            raise SummaryError("INVALID_OUTPUT", "LLM 응답 형식이 올바르지 않습니다.", usage, request_id) from e
        return SummaryResult(summary, usage, request_id)


def _user_message(facts: DefectFacts, days: int) -> str:
    return f"최근 {days}일 셀 판정 집계다. 아침 보고용으로 요약해 줘.\n\n{facts.model_dump_json(indent=2)}"
