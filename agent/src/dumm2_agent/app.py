import logging
import time
from collections.abc import Callable
from datetime import UTC, datetime
from functools import cache
from typing import Annotated

import anthropic
import psycopg
from fastapi import Depends, FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from . import calls, facts
from .config import Settings
from .models import DefectReport, SummaryRequest
from .summary import MODEL, Summarizer, SummaryError

log = logging.getLogger(__name__)

PURPOSE = "defect-summary"

app = FastAPI(title="Dumm2 Agent")

type Connect = Callable[[], psycopg.Connection]


@cache
def _settings() -> Settings:
    return Settings()  # 필수 값(DB 계정)은 환경 변수에서 채운다.


def get_connect() -> Connect:
    settings = _settings()
    return lambda: psycopg.connect(**settings.connection_kwargs())


@cache
def get_summarizer() -> Summarizer:
    return Summarizer(anthropic.Anthropic())


@app.exception_handler(RequestValidationError)
def invalid_request(_: Request, e: RequestValidationError) -> JSONResponse:
    # 백엔드와 같은 RFC 9457 Problem Details 형식. 화면은 detail을 그대로 보여 준다.
    return JSONResponse(
        {
            "type": "about:blank",
            "title": "Bad Request",
            "status": 400,
            "detail": "요청 형식이 올바르지 않습니다. 기간은 1~31일이어야 합니다.",
        },
        status_code=400,
        media_type="application/problem+json",
    )


@app.post("/agent/defect-summaries", response_model=DefectReport)
def create_defect_summary(
    request: SummaryRequest,
    connect: Annotated[Connect, Depends(get_connect)],
    summarizer: Annotated[Summarizer, Depends(get_summarizer)],
) -> DefectReport:
    # 집계는 읽기 전용 트랜잭션으로 읽고, LLM 응답을 기다리는 동안에는 DB 연결을 잡고 있지 않는다.
    with connect() as conn:
        conn.read_only = True
        collected = facts.collect(conn, datetime.now(UTC), request.days)
    if collected.current.total == 0:
        # 요약할 것이 없으면 LLM을 부르지 않는다(비용).
        return DefectReport(days=request.days, facts=collected, summary=None, llm=None)

    # LLM이 실패해도 집계는 MES 값이라 그대로 돌려준다. 요약만 빠지고 이유를 summary_error에 담는다.
    started = time.monotonic()
    try:
        result = summarizer.summarize(collected, request.days)
    except SummaryError as e:
        latency_ms = round((time.monotonic() - started) * 1000)
        outcome = "REFUSED" if e.kind == "REFUSED" else "FAILED"
        log.warning("LLM 호출 실패 kind=%s request_id=%s", e.kind, e.request_id)
        with connect() as conn:
            calls.record(
                conn,
                purpose=PURPOSE,
                requested_model=MODEL,
                outcome=outcome,
                usage=e.usage,
                latency_ms=latency_ms,
                error_type=None if outcome == "REFUSED" else e.kind,
                request_id=e.request_id,
            )
        return DefectReport(days=request.days, facts=collected, summary=None, summary_error=e.message, llm=e.usage)

    with connect() as conn:
        calls.record(
            conn,
            purpose=PURPOSE,
            requested_model=MODEL,
            outcome="OK",
            usage=result.usage,
            latency_ms=result.usage.latency_ms,
            request_id=result.request_id,
        )
    return DefectReport(days=request.days, facts=collected, summary=result.summary, llm=result.usage)
