CREATE TABLE tray (
    code VARCHAR(20) PRIMARY KEY
);

-- 이미 적재한 셀이 있는 트레이도 새 기준정보에 포함한다.
INSERT INTO tray (code) SELECT DISTINCT tray_code FROM tray_slot;
ALTER TABLE tray_slot ADD CONSTRAINT fk_tray_slot_tray FOREIGN KEY (tray_code) REFERENCES tray(code);

-- 반출 및 재사용을 도입할 때 트레이별 작업 회차를 구분한다.
CREATE TABLE tray_pre_aging (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tray_code VARCHAR(20) NOT NULL UNIQUE REFERENCES tray(code),
    cell_count INTEGER NOT NULL CHECK (cell_count BETWEEN 1 AND 24),
    started_at TIMESTAMPTZ NOT NULL,
    ready_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    CHECK (ready_at > started_at),
    CHECK (completed_at IS NULL OR completed_at >= ready_at)
);
