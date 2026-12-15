CREATE TABLE product (
    code VARCHAR(20) PRIMARY KEY,
    name VARCHAR(100) NOT NULL
);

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
