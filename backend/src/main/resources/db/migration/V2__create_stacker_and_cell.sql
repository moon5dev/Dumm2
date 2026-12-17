-- 장착 전에는 자재별 LOT가 비어 있을 수 있다.
-- revision은 장착 상태가 바뀔 때마다 오르며, 작업자 화면이 최신인지 확인하는 데 쓴다.
CREATE TABLE stacker (
    code VARCHAR(20) PRIMARY KEY,
    revision BIGINT NOT NULL DEFAULT 0,
    cathode_lot VARCHAR(60) CHECK (trim(cathode_lot) <> ''),
    anode_lot VARCHAR(60) CHECK (trim(anode_lot) <> ''),
    separator_lot VARCHAR(60) CHECK (trim(separator_lot) <> '')
);

-- 적층에서 발급한 셀 ID. (order_no, request_id)로 같은 등록 요청의 재전송을 구별한다.
CREATE TABLE cell (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_no VARCHAR(30) NOT NULL REFERENCES production_order (order_no),
    request_id UUID NOT NULL,
    UNIQUE (order_no, request_id)
);

-- 완료한 공정마다 한 행. 공정별 투입 자재는 아래 *_result 테이블에 둔다.
CREATE TABLE cell_process_history (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cell_id BIGINT NOT NULL REFERENCES cell (id) ON DELETE CASCADE,
    process_code VARCHAR(20) NOT NULL CHECK (process_code IN ('STACKING', 'PACKAGING', 'SEALING')),
    completed_at TIMESTAMPTZ NOT NULL,
    UNIQUE (cell_id, process_code),
    UNIQUE (id, process_code),
    -- 앞 공정의 완료 이력이 있어야 다음 공정을 기록할 수 있다. 적층은 앞 공정이 없어 NULL이다.
    previous_code VARCHAR(20) GENERATED ALWAYS AS (
        CASE process_code WHEN 'PACKAGING' THEN 'STACKING' WHEN 'SEALING' THEN 'PACKAGING' END
    ) STORED,
    FOREIGN KEY (cell_id, previous_code) REFERENCES cell_process_history (cell_id, process_code)
);

-- 상세 실적은 같은 공정 코드의 이력에만 연결할 수 있다.
-- 롤을 교체해도 생산 당시의 설비와 자재를 추적할 수 있도록 적층 시점 값을 남긴다.
CREATE TABLE stacking_result (
    history_id BIGINT PRIMARY KEY,
    process_code VARCHAR(20) GENERATED ALWAYS AS ('STACKING') STORED,
    stacker_code VARCHAR(20) NOT NULL REFERENCES stacker (code),
    cathode_lot VARCHAR(60) NOT NULL CHECK (trim(cathode_lot) <> ''),
    anode_lot VARCHAR(60) NOT NULL CHECK (trim(anode_lot) <> ''),
    separator_lot VARCHAR(60) NOT NULL CHECK (trim(separator_lot) <> ''),
    FOREIGN KEY (history_id, process_code) REFERENCES cell_process_history (id, process_code) ON DELETE CASCADE
);

CREATE TABLE packaging_result (
    history_id BIGINT PRIMARY KEY,
    process_code VARCHAR(20) GENERATED ALWAYS AS ('PACKAGING') STORED,
    pouch_film_lot VARCHAR(60) NOT NULL CHECK (trim(pouch_film_lot) <> ''),
    FOREIGN KEY (history_id, process_code) REFERENCES cell_process_history (id, process_code) ON DELETE CASCADE
);

CREATE TABLE sealing_result (
    history_id BIGINT PRIMARY KEY,
    process_code VARCHAR(20) GENERATED ALWAYS AS ('SEALING') STORED,
    electrolyte_lot VARCHAR(60) NOT NULL CHECK (trim(electrolyte_lot) <> ''),
    FOREIGN KEY (history_id, process_code) REFERENCES cell_process_history (id, process_code) ON DELETE CASCADE
);
