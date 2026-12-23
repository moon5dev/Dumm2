"""LLM 호출 기록(llm_call). 성공과 실패를 모두 남겨 비용과 오류를 나중에 집계한다."""

from datetime import UTC, datetime

import psycopg

from .models import LlmUsage

INSERT_SQL = """
INSERT INTO llm_call (purpose, requested_model, served_model, outcome, error_type, input_tokens, output_tokens,
                      cache_read_input_tokens, latency_ms, request_id, called_at)
VALUES (%(purpose)s, %(requested_model)s, %(served_model)s, %(outcome)s, %(error_type)s, %(input_tokens)s,
        %(output_tokens)s, %(cache_read_input_tokens)s, %(latency_ms)s, %(request_id)s, %(called_at)s)
"""


def record(
    conn: psycopg.Connection,
    *,
    purpose: str,
    requested_model: str,
    outcome: str,
    usage: LlmUsage | None,
    latency_ms: int,
    error_type: str | None = None,
    request_id: str | None = None,
) -> None:
    conn.execute(
        INSERT_SQL,
        {
            "purpose": purpose,
            "requested_model": requested_model,
            "served_model": usage.served_model if usage else None,
            "outcome": outcome,
            "error_type": error_type,
            "input_tokens": usage.input_tokens if usage else None,
            "output_tokens": usage.output_tokens if usage else None,
            "cache_read_input_tokens": usage.cache_read_input_tokens if usage else None,
            "latency_ms": latency_ms,
            "request_id": request_id,
            "called_at": datetime.now(UTC),
        },
    )
