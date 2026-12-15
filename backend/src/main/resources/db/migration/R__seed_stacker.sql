-- 작업자가 장착한 LOT와 revision을 보존하기 위해 새 설비만 추가한다.
INSERT INTO stacker (code) VALUES
    ('STK-01'),
    ('STK-02')
ON CONFLICT (code) DO NOTHING;
