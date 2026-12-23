from datetime import timedelta

from dumm2_agent.facts import collect


def by_dimension(facts, dimension):
    return [(b.value, b.total, b.ng, b.ng_rate) for b in facts.breakdowns if b.dimension == dimension]


def test_compares_the_last_week_with_the_week_before(sample_db, today):
    # when
    with sample_db() as conn:
        facts = collect(conn, today, days=7)

    # then: 샘플은 하루 48셀씩 14일. 최근 7일에만 불량이 있다.
    assert (facts.current.total, facts.current.ng, facts.current.ng_rate) == (336, 59, 17.6)
    assert (facts.previous.total, facts.previous.ng) == (336, 0)
    assert facts.current.a + facts.current.b + facts.current.ng == facts.current.total


def test_counts_failing_items_per_measurement(sample_db, today):
    with sample_db() as conn:
        facts = collect(conn, today, days=7)

    ng_by_item = {item.item: item.ng for item in facts.items}
    assert ng_by_item == {"용량": 0, "내부저항": 0, "자가방전": 59}


def test_ranks_lots_and_machines_by_defect_rate(sample_db, today):
    with sample_db() as conn:
        facts = collect(conn, today, days=7)

    # 불량은 STK-02가 쓴 분리막 SEP-B01 셀에만 있다.
    assert by_dimension(facts, "분리막 LOT")[0] == ("SEP-B01", 144, 59, 41.0)
    assert by_dimension(facts, "적층기") == [("STK-02", 168, 59, 35.1), ("STK-01", 168, 0, 0.0)]
    # 전해액도 같은 시기에 바뀌었지만 EL-102를 쓴 STK-01 셀은 정상이라 불량률이 낮게 나온다.
    assert by_dimension(facts, "전해액 LOT") == [("EL-102", 288, 59, 20.5), ("EL-101", 48, 0, 0.0)]
    assert len(by_dimension(facts, "양극 LOT")) == 5  # 차원마다 상위 5개만 남긴다.


def test_period_includes_its_start_and_excludes_its_end(sample_db, today):
    # given: 샘플의 판정 시각은 생산일 + 219시간 + 칸 번호(분)이다.
    # 이 끝 시각에는 8일째 첫 칸이, 시작 시각에는 1일째 첫 칸이 판정됐다.
    end = today - timedelta(days=7) + timedelta(hours=3, minutes=1)

    with sample_db() as conn:
        facts = collect(conn, end, days=7)

    # 시작 시각 셀 2개(트레이 두 개의 1번 칸)는 들어가고, 끝 시각 셀 2개는 빠진다.
    assert facts.current.total == 336
    assert facts.previous.total == 0


def test_empty_period_has_no_items_or_breakdowns(empty_db, today):
    with empty_db() as conn:
        facts = collect(conn, today, days=7)

    assert facts.current.total == 0
    assert facts.current.ng_rate == 0.0
    assert facts.items == []
    assert facts.breakdowns == []
