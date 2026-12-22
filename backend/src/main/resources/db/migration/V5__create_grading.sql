-- 등급 판정 기준. 등록한 버전은 고치지 않고 새 버전을 추가한다.
-- 판정마다 적용한 버전을 남기므로 기준이 바뀌어도 과거 판정을 같은 결과로 다시 계산할 수 있다.
CREATE TABLE grading_rule (
    version INTEGER PRIMARY KEY CHECK (version > 0),
    capacity_min_a NUMERIC(5, 2) NOT NULL,
    capacity_min_b NUMERIC(5, 2) NOT NULL,
    acir_max_a NUMERIC(5, 3) NOT NULL,
    acir_max_b NUMERIC(5, 3) NOT NULL,
    self_discharge_max_a NUMERIC(5, 3) NOT NULL,
    self_discharge_max_b NUMERIC(5, 3) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    -- A 기준이 B 기준보다 느슨하면 B 등급이 생길 수 없다.
    CHECK (capacity_min_b > 0 AND capacity_min_a >= capacity_min_b),
    CHECK (acir_max_a > 0 AND acir_max_a <= acir_max_b),
    CHECK (self_discharge_max_a >= 0 AND self_discharge_max_a <= self_discharge_max_b)
);

-- 공장 설정의 기준 v1.
INSERT INTO grading_rule VALUES (1, 60.00, 59.00, 0.800, 1.000, 0.100, 0.200, now());

-- 셀당 판정 한 번. 기본 키가 셀 ID라서 같은 셀이 두 번 판정되지 않는다.
CREATE TABLE cell_grading (
    cell_id BIGINT PRIMARY KEY REFERENCES cell (id),
    rule_version INTEGER NOT NULL REFERENCES grading_rule (version),
    grade VARCHAR(2) NOT NULL CHECK (grade IN ('A', 'B', 'NG')),
    capacity_ah NUMERIC(5, 2) NOT NULL CHECK (capacity_ah > 0),
    acir_milliohm NUMERIC(5, 3) NOT NULL CHECK (acir_milliohm > 0),
    self_discharge_mv_per_day NUMERIC(5, 3) NOT NULL CHECK (self_discharge_mv_per_day >= 0),
    graded_at TIMESTAMPTZ NOT NULL
);
