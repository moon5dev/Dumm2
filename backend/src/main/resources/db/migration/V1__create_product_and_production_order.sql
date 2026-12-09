-- 제품 기준정보. 값은 docs/factory.md의 제품 표를 따른다.
-- 실제 공장에서는 ERP나 PLM이 기준정보를 내려보내지만, Dumm2는 세 제품을 마이그레이션으로 넣어 둔다.
CREATE TABLE product (
    code VARCHAR(20) PRIMARY KEY,
    name VARCHAR(100) NOT NULL
);

INSERT INTO product (code, name) VALUES
    ('D2-P60', '파우치형 셀 60 Ah'),
    ('D2-M12', '모듈 12S'),
    ('D2-K96', '팩 96S');

-- ERP가 내려보낸 생산오더.
-- order_no 고유 제약은 같은 오더가 동시에 두 번 들어올 때 한 건만 남게 하는 마지막 방어선이다.
CREATE TABLE production_order (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_no VARCHAR(30) NOT NULL,
    product_code VARCHAR(20) NOT NULL REFERENCES product (code),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    due_date DATE NOT NULL,
    received_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_production_order_order_no UNIQUE (order_no)
);
