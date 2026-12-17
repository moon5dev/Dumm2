-- Dumm2에서는 docs/factory.md의 제품 목록을 기준으로 제품명을 관리한다.
INSERT INTO product (code, name, type) VALUES
    ('D2-P60', '파우치형 셀 60 Ah', 'CELL'),
    ('D2-M12', '모듈 12S', 'MODULE'),
    ('D2-K96', '팩 96S', 'PACK')
ON CONFLICT (code) DO UPDATE SET name = EXCLUDED.name, type = EXCLUDED.type
WHERE (product.name, product.type) IS DISTINCT FROM (EXCLUDED.name, EXCLUDED.type);
