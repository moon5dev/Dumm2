from collections.abc import Iterator

import pytest
from fake_claude import SUMMARY, FakeClaude, error
from fastapi.testclient import TestClient

from dumm2_agent.app import app, get_connect, get_summarizer
from dumm2_agent.summary import MODEL, Summarizer


@pytest.fixture
def claude() -> FakeClaude:
    return FakeClaude()


@pytest.fixture
def api(sample_db, claude) -> Iterator[TestClient]:
    with sample_db() as conn:
        conn.execute("DELETE FROM llm_call")
    app.dependency_overrides[get_connect] = lambda: sample_db
    app.dependency_overrides[get_summarizer] = lambda: Summarizer(claude.client())
    yield TestClient(app)
    app.dependency_overrides.clear()


def recorded_calls(connect) -> list[tuple]:
    with connect() as conn:
        return conn.execute(
            "SELECT purpose, requested_model, served_model, outcome, error_type, input_tokens, output_tokens"
            " FROM llm_call ORDER BY id"
        ).fetchall()


def test_summarizes_recent_gradings_and_records_token_usage(api, claude, sample_db):
    # when
    response = api.post("/agent/defect-summaries", json={"days": 7})

    # then
    assert response.status_code == 200
    body = response.json()
    assert body["days"] == 7
    assert body["facts"]["current"]["total"] > 0
    assert body["summary"]["nextChecks"] == SUMMARY["nextChecks"]
    assert body["llm"] == {
        "requestedModel": MODEL,
        "servedModel": MODEL,
        "inputTokens": 1500,
        "outputTokens": 320,
        "cacheReadInputTokens": 0,
        "latencyMs": body["llm"]["latencyMs"],
    }
    assert len(claude.requests) == 1
    assert recorded_calls(sample_db) == [("defect-summary", MODEL, MODEL, "OK", None, 1500, 320)]


@pytest.mark.parametrize("request_body", [{"days": 0}, {"days": 32}, {"days": "abc"}])
def test_rejects_period_outside_one_to_thirty_one_days(api, claude, request_body):
    response = api.post("/agent/defect-summaries", json=request_body)

    assert response.status_code == 400
    assert response.headers["content-type"] == "application/problem+json"
    assert response.json()["detail"] == "요청 형식이 올바르지 않습니다. 기간은 1~31일이어야 합니다."
    assert claude.requests == []


def test_does_not_call_the_llm_when_nothing_was_graded(empty_db, claude):
    # given
    app.dependency_overrides[get_connect] = lambda: empty_db
    app.dependency_overrides[get_summarizer] = lambda: Summarizer(claude.client())
    try:
        # when
        response = TestClient(app).post("/agent/defect-summaries", json={"days": 7})
    finally:
        app.dependency_overrides.clear()

    # then
    assert response.status_code == 200
    assert response.json()["summary"] is None
    assert response.json()["summaryError"] is None
    assert response.json()["llm"] is None
    assert claude.requests == []
    assert recorded_calls(empty_db) == []


def test_llm_failure_still_returns_the_facts_and_is_recorded(api, claude, sample_db):
    # given
    claude.respond = lambda _: error(529)

    # when
    response = api.post("/agent/defect-summaries", json={"days": 7})

    # then: 숫자는 LLM 없이도 볼 수 있어야 한다.
    assert response.status_code == 200
    body = response.json()
    assert body["summary"] is None
    assert body["summaryError"] == "LLM 서비스가 요청을 처리하지 못했습니다."
    assert body["facts"]["current"]["total"] > 0
    assert recorded_calls(sample_db) == [("defect-summary", MODEL, None, "FAILED", "API_ERROR", None, None)]
