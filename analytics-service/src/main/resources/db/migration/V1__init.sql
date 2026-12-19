CREATE TABLE delivery_facts (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    event_id UUID NOT NULL,
    endpoint_id UUID NOT NULL,
    replay_generation INTEGER NOT NULL,
    status VARCHAR(32) NOT NULL,
    http_status INTEGER,
    latency_ms INTEGER,
    error_code VARCHAR(64),
    occurred_at TIMESTAMPTZ NOT NULL,
    message_id UUID NOT NULL,
    CONSTRAINT uq_delivery_facts_message UNIQUE (message_id)
);

CREATE INDEX idx_delivery_facts_tenant_occurred ON delivery_facts (tenant_id, occurred_at DESC);
CREATE INDEX idx_delivery_facts_tenant_endpoint ON delivery_facts (tenant_id, endpoint_id, occurred_at DESC);

CREATE TABLE daily_endpoint_stats (
    tenant_id UUID NOT NULL,
    endpoint_id UUID NOT NULL,
    day DATE NOT NULL,
    success_count BIGINT NOT NULL DEFAULT 0,
    failed_count BIGINT NOT NULL DEFAULT 0,
    exhausted_count BIGINT NOT NULL DEFAULT 0,
    latency_sum_ms BIGINT NOT NULL DEFAULT 0,
    latency_count BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, endpoint_id, day)
);

CREATE TABLE processed_messages (
    message_id UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL
);
