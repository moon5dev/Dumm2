-- 화성기. 한 대에 트레이 칸이 1~8번까지 있다(공장 설정).
CREATE TABLE formation_machine (
    code VARCHAR(20) PRIMARY KEY
);

-- 트레이의 화성기 투입(Track In)과 반출(Track Out).
-- 반출해도 행을 지우지 않으므로 "그때 어느 칸에 있었나"가 남는다.
-- 트레이 재사용 전까지는 트레이당 한 번만 투입한다.
CREATE TABLE tray_formation (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tray_code VARCHAR(20) NOT NULL UNIQUE REFERENCES tray (code),
    machine_code VARCHAR(20) NOT NULL REFERENCES formation_machine (code),
    position_no INTEGER NOT NULL CHECK (position_no BETWEEN 1 AND 8),
    tracked_in_at TIMESTAMPTZ NOT NULL,
    tracked_out_at TIMESTAMPTZ,
    CHECK (tracked_out_at IS NULL OR tracked_out_at >= tracked_in_at)
);

-- 반출 전 트레이는 칸마다 하나. 서비스가 화성기 행을 잠그고 먼저 확인하고, 이 인덱스는 그 확인이 빠졌을 때의 안전망이다.
CREATE UNIQUE INDEX tray_formation_occupied_position
    ON tray_formation (machine_code, position_no)
    WHERE tracked_out_at IS NULL;

-- 프리에이징과 같은 구조. 시작할 때 완료 가능 시각을 계산해 저장한다.
CREATE TABLE tray_aging (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tray_code VARCHAR(20) NOT NULL UNIQUE REFERENCES tray (code),
    started_at TIMESTAMPTZ NOT NULL,
    ready_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    CHECK (ready_at > started_at),
    CHECK (completed_at IS NULL OR completed_at >= ready_at)
);
