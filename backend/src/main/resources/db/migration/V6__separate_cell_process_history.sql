-- 기존 셀 ID, IDENTITY 시퀀스, 오더별 요청 키와 tray_slot의 참조를 유지한다.
ALTER TABLE assembled_cell RENAME TO cell;

CREATE TABLE cell_process_history (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cell_id BIGINT NOT NULL REFERENCES cell(id) ON DELETE CASCADE,
    process_code VARCHAR(20) NOT NULL CHECK (process_code IN ('STACKING', 'PACKAGING', 'SEALING')),
    completed_at TIMESTAMPTZ NOT NULL,
    UNIQUE (cell_id, process_code),
    UNIQUE (id, process_code),
    -- 현재 라인에서는 앞 공정의 완료 이력이 있어야 다음 실적을 기록할 수 있다.
    previous_code VARCHAR(20) GENERATED ALWAYS AS (
        CASE process_code WHEN 'PACKAGING' THEN 'STACKING' WHEN 'SEALING' THEN 'PACKAGING' END
    ) STORED,
    FOREIGN KEY (cell_id, previous_code) REFERENCES cell_process_history(cell_id, process_code)
);

-- 상세 실적은 같은 공정 코드의 이력에만 연결할 수 있다.
CREATE TABLE stacking_result (
    history_id BIGINT PRIMARY KEY,
    process_code VARCHAR(20) GENERATED ALWAYS AS ('STACKING') STORED,
    stacker_code VARCHAR(20) NOT NULL REFERENCES stacker(code),
    cathode_lot VARCHAR(60) NOT NULL CHECK (trim(cathode_lot) <> ''),
    anode_lot VARCHAR(60) NOT NULL CHECK (trim(anode_lot) <> ''),
    separator_lot VARCHAR(60) NOT NULL CHECK (trim(separator_lot) <> ''),
    FOREIGN KEY (history_id, process_code) REFERENCES cell_process_history(id, process_code) ON DELETE CASCADE
);

CREATE TABLE packaging_result (
    history_id BIGINT PRIMARY KEY,
    process_code VARCHAR(20) GENERATED ALWAYS AS ('PACKAGING') STORED,
    pouch_film_lot VARCHAR(60) NOT NULL CHECK (trim(pouch_film_lot) <> ''),
    FOREIGN KEY (history_id, process_code) REFERENCES cell_process_history(id, process_code) ON DELETE CASCADE
);

CREATE TABLE sealing_result (
    history_id BIGINT PRIMARY KEY,
    process_code VARCHAR(20) GENERATED ALWAYS AS ('SEALING') STORED,
    electrolyte_lot VARCHAR(60) NOT NULL CHECK (trim(electrolyte_lot) <> ''),
    FOREIGN KEY (history_id, process_code) REFERENCES cell_process_history(id, process_code) ON DELETE CASCADE
);

INSERT INTO cell_process_history (cell_id, process_code, completed_at)
SELECT id, 'STACKING', assembled_at FROM cell;

INSERT INTO cell_process_history (cell_id, process_code, completed_at)
SELECT id, 'PACKAGING', packaged_at FROM cell WHERE packaged_at IS NOT NULL;

INSERT INTO cell_process_history (cell_id, process_code, completed_at)
SELECT id, 'SEALING', sealed_at FROM cell WHERE sealed_at IS NOT NULL;

INSERT INTO stacking_result (history_id, stacker_code, cathode_lot, anode_lot, separator_lot)
SELECT h.id, c.stacker_code, c.cathode_lot, c.anode_lot, c.separator_lot
FROM cell c JOIN cell_process_history h ON h.cell_id = c.id AND h.process_code = 'STACKING';

INSERT INTO packaging_result (history_id, pouch_film_lot)
SELECT h.id, c.pouch_film_lot
FROM cell c JOIN cell_process_history h ON h.cell_id = c.id AND h.process_code = 'PACKAGING';

INSERT INTO sealing_result (history_id, electrolyte_lot)
SELECT h.id, c.electrolyte_lot
FROM cell c JOIN cell_process_history h ON h.cell_id = c.id AND h.process_code = 'SEALING';

-- 원본을 비우기 전에 미완료 공정의 NULL까지 셀별로 대조한다.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM cell c
        LEFT JOIN cell_process_history s ON s.cell_id = c.id AND s.process_code = 'STACKING'
        LEFT JOIN stacking_result sr ON sr.history_id = s.id
        LEFT JOIN cell_process_history p ON p.cell_id = c.id AND p.process_code = 'PACKAGING'
        LEFT JOIN packaging_result pr ON pr.history_id = p.id
        LEFT JOIN cell_process_history e ON e.cell_id = c.id AND e.process_code = 'SEALING'
        LEFT JOIN sealing_result er ON er.history_id = e.id
        WHERE (c.assembled_at, c.stacker_code, c.cathode_lot, c.anode_lot, c.separator_lot,
               c.packaged_at, c.pouch_film_lot, c.sealed_at, c.electrolyte_lot)
            IS DISTINCT FROM
              (s.completed_at, sr.stacker_code, sr.cathode_lot, sr.anode_lot, sr.separator_lot,
               p.completed_at, pr.pouch_film_lot, e.completed_at, er.electrolyte_lot)
    ) THEN
        RAISE EXCEPTION 'Cell process history does not match the original assembly records';
    END IF;
END $$;

ALTER TABLE cell
    DROP COLUMN stacker_code,
    DROP COLUMN cathode_lot,
    DROP COLUMN anode_lot,
    DROP COLUMN separator_lot,
    DROP COLUMN assembled_at,
    DROP COLUMN pouch_film_lot,
    DROP COLUMN packaged_at,
    DROP COLUMN electrolyte_lot,
    DROP COLUMN sealed_at;
