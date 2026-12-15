-- 장착 전에는 자재별 LOT가 비어 있을 수 있다.
CREATE TABLE stacker (
    code VARCHAR(20) PRIMARY KEY,
    revision BIGINT NOT NULL DEFAULT 0,
    cathode_lot VARCHAR(60) CHECK (trim(cathode_lot) <> ''),
    anode_lot VARCHAR(60) CHECK (trim(anode_lot) <> ''),
    separator_lot VARCHAR(60) CHECK (trim(separator_lot) <> '')
);

-- 롤을 교체해도 생산 당시의 자재를 추적할 수 있도록 세 LOT를 셀에 기록한다.
CREATE TABLE assembled_cell (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_no VARCHAR(30) NOT NULL REFERENCES production_order(order_no),
    stacker_code VARCHAR(20) NOT NULL REFERENCES stacker(code),
    request_id UUID NOT NULL,
    cathode_lot VARCHAR(60) NOT NULL CHECK (trim(cathode_lot) <> ''),
    anode_lot VARCHAR(60) NOT NULL CHECK (trim(anode_lot) <> ''),
    separator_lot VARCHAR(60) NOT NULL CHECK (trim(separator_lot) <> ''),
    assembled_at TIMESTAMPTZ NOT NULL,
    UNIQUE (order_no, request_id)
);
