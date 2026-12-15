-- Dumm2에서는 docs/factory.md의 제품 목록을 기준으로 제품명을 관리한다.
INSERT INTO product (code, name) VALUES
    ('D2-P60', '파우치형 셀 60 Ah'),
    ('D2-M12', '모듈 12S'),
    ('D2-K96', '팩 96S')
ON CONFLICT (code) DO UPDATE SET name = EXCLUDED.name
WHERE product.name IS DISTINCT FROM EXCLUDED.name;
