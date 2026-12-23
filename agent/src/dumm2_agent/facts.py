"""판정 결과 집계. 숫자는 여기서 SQL로 계산하고, LLM에는 결과만 넘긴다."""

from datetime import datetime, timedelta

import psycopg
from psycopg.rows import dict_row

from .models import Breakdown, DefectFacts, ItemCount, Period, percent

PERIOD_SQL = """
SELECT graded_at >= %(start)s AS is_current, grade, count(*) AS cells
FROM cell_grading
WHERE graded_at >= %(previous_start)s AND graded_at < %(end)s
GROUP BY 1, 2
"""

# 항목별 등급은 셀을 판정한 기준 버전으로 다시 계산한다. 경계값은 좋은 쪽에 포함한다(Thresholds.judge와 같다).
ITEM_SQL = """
WITH item_grade AS (
    SELECT CASE WHEN g.capacity_ah >= r.capacity_min_a THEN 'A'
                WHEN g.capacity_ah >= r.capacity_min_b THEN 'B' ELSE 'NG' END AS capacity,
           CASE WHEN g.acir_milliohm <= r.acir_max_a THEN 'A'
                WHEN g.acir_milliohm <= r.acir_max_b THEN 'B' ELSE 'NG' END AS acir,
           CASE WHEN g.self_discharge_mv_per_day <= r.self_discharge_max_a THEN 'A'
                WHEN g.self_discharge_mv_per_day <= r.self_discharge_max_b THEN 'B' ELSE 'NG' END AS self_discharge
    FROM cell_grading g
    JOIN grading_rule r ON r.version = g.rule_version
    WHERE g.graded_at >= %(start)s AND g.graded_at < %(end)s
)
SELECT i.item,
       count(*) FILTER (WHERE i.grade = 'B') AS b,
       count(*) FILTER (WHERE i.grade = 'NG') AS ng
FROM item_grade
CROSS JOIN LATERAL (VALUES ('capacity', capacity), ('acir', acir), ('self_discharge', self_discharge)) AS i(item, grade)
GROUP BY i.item
"""

# 셀 하나를 적층 자재, 전해액, 화성기까지 이어 붙인 뒤 차원별로 한 번에 묶는다(GROUPING SETS).
# 각 묶음에서 다른 차원 열은 NULL이므로 COALESCE로 묶은 값을 꺼낸다.
BREAKDOWN_SQL = """
WITH graded AS (
    SELECT g.grade, sr.stacker_code, sr.cathode_lot, sr.anode_lot, sr.separator_lot,
           se.electrolyte_lot, f.machine_code
    FROM cell_grading g
    JOIN cell_process_history sh ON sh.cell_id = g.cell_id AND sh.process_code = 'STACKING'
    JOIN stacking_result sr ON sr.history_id = sh.id
    JOIN cell_process_history eh ON eh.cell_id = g.cell_id AND eh.process_code = 'SEALING'
    JOIN sealing_result se ON se.history_id = eh.id
    JOIN tray_slot ts ON ts.cell_id = g.cell_id
    JOIN tray_formation f ON f.tray_code = ts.tray_code
    WHERE g.graded_at >= %(start)s AND g.graded_at < %(end)s
), grouped AS (
    SELECT CASE WHEN GROUPING(stacker_code) = 0 THEN 'stacker'
                WHEN GROUPING(cathode_lot) = 0 THEN 'cathode_lot'
                WHEN GROUPING(anode_lot) = 0 THEN 'anode_lot'
                WHEN GROUPING(separator_lot) = 0 THEN 'separator_lot'
                WHEN GROUPING(electrolyte_lot) = 0 THEN 'electrolyte_lot'
                ELSE 'formation_machine' END AS dimension,
           COALESCE(stacker_code, cathode_lot, anode_lot, separator_lot, electrolyte_lot, machine_code) AS value,
           count(*) AS total,
           count(*) FILTER (WHERE grade = 'B') AS b,
           count(*) FILTER (WHERE grade = 'NG') AS ng
    FROM graded
    GROUP BY GROUPING SETS ((stacker_code), (cathode_lot), (anode_lot), (separator_lot), (electrolyte_lot),
                            (machine_code))
), ranked AS (
    SELECT grouped.*,
           row_number() OVER (PARTITION BY dimension ORDER BY ng::numeric / total DESC, total DESC, value) AS rank
    FROM grouped
)
SELECT dimension, value, total, b, ng
FROM ranked
WHERE rank <= %(top)s
ORDER BY dimension, rank
"""

ITEM_LABEL = {"capacity": "용량", "acir": "내부저항", "self_discharge": "자가방전"}
DIMENSION_LABEL = {
    "stacker": "적층기",
    "cathode_lot": "양극 LOT",
    "anode_lot": "음극 LOT",
    "separator_lot": "분리막 LOT",
    "electrolyte_lot": "전해액 LOT",
    "formation_machine": "화성기",
}
DIMENSION_ORDER = list(DIMENSION_LABEL)


def collect(conn: psycopg.Connection, end: datetime, days: int, top: int = 5) -> DefectFacts:
    """[end - days, end) 기간과 그 직전 같은 길이 기간의 판정 결과를 모은다."""
    start = end - timedelta(days=days)
    previous_start = start - timedelta(days=days)
    params = {"start": start, "previous_start": previous_start, "end": end, "top": top}
    with conn.cursor(row_factory=dict_row) as cur:
        periods = cur.execute(PERIOD_SQL, params).fetchall()
        items = cur.execute(ITEM_SQL, params).fetchall()
        breakdowns = cur.execute(BREAKDOWN_SQL, params).fetchall()

    def period(is_current: bool, period_start: datetime, period_end: datetime) -> Period:
        counts = {row["grade"]: row["cells"] for row in periods if row["is_current"] == is_current}
        total = sum(counts.values())
        b, ng = counts.get("B", 0), counts.get("NG", 0)
        return Period(
            start=period_start,
            end=period_end,
            total=total,
            a=counts.get("A", 0),
            b=b,
            ng=ng,
            b_rate=percent(b, total),
            ng_rate=percent(ng, total),
        )

    by_item = {row["item"]: row for row in items}
    return DefectFacts(
        current=period(True, start, end),
        previous=period(False, previous_start, start),
        items=[
            ItemCount(item=label, b=by_item[key]["b"], ng=by_item[key]["ng"])
            for key, label in ITEM_LABEL.items()
            if key in by_item
        ],
        breakdowns=[
            Breakdown(
                dimension=DIMENSION_LABEL[row["dimension"]],
                value=row["value"],
                total=row["total"],
                b=row["b"],
                ng=row["ng"],
                ng_rate=percent(row["ng"], row["total"]),
            )
            for row in sorted(breakdowns, key=lambda row: DIMENSION_ORDER.index(row["dimension"]))
        ],
    )
