-- 트레이 행 한 개가 적재와 프리에이징 시작·완료를 조정하는 잠금 기준이다.
CREATE TABLE tray (
    code VARCHAR(20) PRIMARY KEY
);

-- 빈 칸도 행으로 둔다. 칸 행을 잠가 두 셀이 한 칸을 차지하지 못하게 하고,
-- cell_id 고유 제약으로 한 셀이 두 칸에 들어가지 못하게 한다.
CREATE TABLE tray_slot (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tray_code VARCHAR(20) NOT NULL REFERENCES tray (code),
    slot_no INTEGER NOT NULL CHECK (slot_no BETWEEN 1 AND 24),
    cell_id BIGINT UNIQUE REFERENCES cell (id),
    loaded_at TIMESTAMPTZ,
    UNIQUE (tray_code, slot_no),
    CHECK ((cell_id IS NULL) = (loaded_at IS NULL))
);

-- 반출이 없어 지금은 트레이당 한 회만 진행한다. 재사용하려면 회차별 행과 그때의 셀 목록이 필요하다.
CREATE TABLE tray_pre_aging (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tray_code VARCHAR(20) NOT NULL UNIQUE REFERENCES tray (code),
    cell_count INTEGER NOT NULL CHECK (cell_count BETWEEN 1 AND 24),
    started_at TIMESTAMPTZ NOT NULL,
    ready_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    CHECK (ready_at > started_at),
    CHECK (completed_at IS NULL OR completed_at >= ready_at)
);
