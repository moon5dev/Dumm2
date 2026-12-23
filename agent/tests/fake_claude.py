"""실제 네트워크 없이 Anthropic SDK를 쓰는 테스트 도구. SDK가 보내는 HTTP 요청을 가로채 응답을 정해 준다."""

import json
from collections.abc import Callable
from datetime import UTC, datetime

import anthropic
import httpx2

from dumm2_agent.models import DefectFacts, Period
from dumm2_agent.summary import MODEL

SUMMARY = {
    "headline": "최근 7일 불량률이 0%에서 17.6%로 올랐다.",
    "findings": ["불량 59건이 모두 자가방전 항목이다.", "분리막 SEP-B01 셀의 불량률이 41.0%다."],
    "nextChecks": ["SEP-B01 입고 검사 기록을 확인한다."],
}


def message(text: str = json.dumps(SUMMARY), *, stop_reason: str = "end_turn", model: str = MODEL) -> dict:
    return {
        "id": "msg_test",
        "type": "message",
        "role": "assistant",
        "model": model,
        "content": [{"type": "text", "text": text}],
        "stop_reason": stop_reason,
        "stop_sequence": None,
        "usage": {
            "input_tokens": 1500,
            "output_tokens": 320,
            "cache_read_input_tokens": 0,
            "cache_creation_input_tokens": 0,
        },
    }


class FakeClaude:
    """보낸 요청을 기록하고, respond가 돌려준 응답을 SDK에 넘긴다."""

    def __init__(self, respond: Callable[[httpx2.Request], httpx2.Response] | None = None):
        self.requests: list[httpx2.Request] = []
        self.respond = respond or (lambda _: ok())

    def handle(self, request: httpx2.Request) -> httpx2.Response:
        self.requests.append(request)
        return self.respond(request)

    def client(self) -> anthropic.Anthropic:
        return anthropic.Anthropic(
            api_key="test-key",
            max_retries=0,
            http_client=anthropic.DefaultHttpxClient(transport=httpx2.MockTransport(self.handle)),
        )

    def body(self, index: int = 0) -> dict:
        return json.loads(self.requests[index].content)


def ok(body: dict | None = None) -> httpx2.Response:
    return httpx2.Response(200, json=body or message(), headers={"request-id": "req_test"})


def error(status: int) -> httpx2.Response:
    return httpx2.Response(
        status,
        json={"type": "error", "error": {"type": "test_error", "message": "test"}},
        headers={"request-id": "req_error"},
    )


def small_facts() -> DefectFacts:
    now = datetime(2026, 12, 23, tzinfo=UTC)
    period = Period(start=now, end=now, total=48, a=40, b=6, ng=2, b_rate=12.5, ng_rate=4.2)
    return DefectFacts(current=period, previous=period, items=[], breakdowns=[])
