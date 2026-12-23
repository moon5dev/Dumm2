-- Agent 서비스(agent/)가 LLM을 호출할 때마다 남기는 기록. 비용과 실패를 나중에 집계하려고 둔다.
-- 테이블은 스키마를 한곳에서 관리하려고 Flyway가 만들고, 쓰는 쪽은 Agent 서비스다.
-- 실패한 호출도 남긴다. 토큰 수는 응답을 받지 못했으면 비어 있다.
CREATE TABLE llm_call (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    purpose VARCHAR(40) NOT NULL,
    requested_model VARCHAR(60) NOT NULL,
    served_model VARCHAR(60),
    outcome VARCHAR(20) NOT NULL CHECK (outcome IN ('OK', 'REFUSED', 'FAILED')),
    error_type VARCHAR(60),
    input_tokens INTEGER CHECK (input_tokens >= 0),
    output_tokens INTEGER CHECK (output_tokens >= 0),
    cache_read_input_tokens INTEGER CHECK (cache_read_input_tokens >= 0),
    cache_creation_input_tokens INTEGER CHECK (cache_creation_input_tokens >= 0),
    latency_ms INTEGER NOT NULL CHECK (latency_ms >= 0),
    request_id VARCHAR(100),
    called_at TIMESTAMPTZ NOT NULL,
    CHECK ((outcome = 'FAILED') = (error_type IS NOT NULL))
);
