import anthropic
import httpx2
import pytest
from fake_claude import SUMMARY, FakeClaude, error, message, ok, small_facts

from dumm2_agent.summary import FALLBACK_BETA, MODEL, Summarizer, SummaryError


def test_sends_facts_with_structured_output_and_fallback():
    # given
    claude = FakeClaude()

    # when
    result = Summarizer(claude.client()).summarize(small_facts(), days=7)

    # then: 요청
    body = claude.body()
    assert body["model"] == MODEL
    assert body["fallbacks"] == "default"
    assert FALLBACK_BETA in claude.requests[0].headers["anthropic-beta"]
    assert body["output_config"]["effort"] == "medium"
    assert body["output_config"]["format"]["type"] == "json_schema"
    assert "nextChecks" in body["output_config"]["format"]["schema"]["properties"]
    assert '"ng_rate": 4.2' in body["messages"][0]["content"]
    assert "집계에 없는 숫자" in body["system"]

    # then: 응답
    assert result.summary.headline == SUMMARY["headline"]
    assert result.summary.next_checks == SUMMARY["nextChecks"]
    assert (result.usage.input_tokens, result.usage.output_tokens) == (1500, 320)
    assert result.usage.served_model == MODEL
    assert result.request_id == "req_test"


def test_reports_the_model_that_actually_answered():
    # given: 요청한 모델이 거절해 대체 모델이 답했다.
    claude = FakeClaude(lambda _: ok(message(model="claude-opus-4-8")))

    result = Summarizer(claude.client()).summarize(small_facts(), days=7)

    assert (result.usage.requested_model, result.usage.served_model) == (MODEL, "claude-opus-4-8")


def test_refusal_keeps_usage_for_the_record():
    claude = FakeClaude(lambda _: ok(message("", stop_reason="refusal")))

    with pytest.raises(SummaryError) as raised:
        Summarizer(claude.client()).summarize(small_facts(), days=7)

    assert raised.value.kind == "REFUSED"
    assert raised.value.usage is not None and raised.value.usage.input_tokens == 1500


def test_truncated_answer_is_an_error():
    claude = FakeClaude(lambda _: ok(message('{"headline": "최근', stop_reason="max_tokens")))

    with pytest.raises(SummaryError) as raised:
        Summarizer(claude.client()).summarize(small_facts(), days=7)

    assert raised.value.kind == "INCOMPLETE"


def test_answer_that_does_not_match_the_schema_is_an_error():
    claude = FakeClaude(lambda _: ok(message('{"headline": "요약"}')))

    with pytest.raises(SummaryError) as raised:
        Summarizer(claude.client()).summarize(small_facts(), days=7)

    assert raised.value.kind == "INVALID_OUTPUT"
    assert raised.value.usage is not None


@pytest.mark.parametrize(
    ("status", "kind"),
    [(401, "AUTHENTICATION"), (429, "RATE_LIMITED"), (500, "API_ERROR"), (529, "API_ERROR")],
)
def test_maps_api_errors(status, kind):
    claude = FakeClaude(lambda _: error(status))

    with pytest.raises(SummaryError) as raised:
        Summarizer(claude.client()).summarize(small_facts(), days=7)

    assert raised.value.kind == kind


def test_connection_failure():
    def refuse(request: httpx2.Request) -> httpx2.Response:
        raise httpx2.ConnectError("connection refused", request=request)

    with pytest.raises(SummaryError) as raised:
        Summarizer(FakeClaude(refuse).client()).summarize(small_facts(), days=7)

    assert raised.value.kind == "CONNECTION"


def test_missing_credentials(monkeypatch, tmp_path):
    # given: 키도 로그인 정보(ant auth login)도 없다.
    for name in ("ANTHROPIC_API_KEY", "ANTHROPIC_AUTH_TOKEN", "ANTHROPIC_PROFILE"):
        monkeypatch.delenv(name, raising=False)
    monkeypatch.setenv("HOME", str(tmp_path))
    monkeypatch.setenv("XDG_CONFIG_HOME", str(tmp_path))

    with pytest.raises(SummaryError) as raised:
        Summarizer(anthropic.Anthropic(max_retries=0)).summarize(small_facts(), days=7)

    assert raised.value.kind == "NO_CREDENTIALS"
