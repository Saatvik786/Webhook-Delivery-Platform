CREATE TABLE endpoint_projections (
    tenant_id UUID NOT NULL,
    endpoint_id UUID NOT NULL,
    url VARCHAR(2048),
    secret_ciphertext BYTEA,
    secret_iv BYTEA,
    secret_tag BYTEA,
    config_version BIGINT NOT NULL DEFAULT 0,
    secret_version BIGINT NOT NULL DEFAULT 0,
    timeout_ms INTEGER NOT NULL DEFAULT 10000,
    max_retries INTEGER NOT NULL DEFAULT 5,
    status VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN',
    updated_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, endpoint_id)
);

CREATE TABLE deliveries (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    event_id UUID NOT NULL,
    endpoint_id UUID NOT NULL,
    event_type VARCHAR(200) NOT NULL,
    payload JSONB NOT NULL,
    replay_generation INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    max_attempts INTEGER NOT NULL,
    prepare_retry_count INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ,
    last_error_code VARCHAR(64),
    last_http_status INTEGER,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_deliveries_event_endpoint UNIQUE (event_id, endpoint_id)
);

CREATE INDEX idx_deliveries_tenant_event ON deliveries (tenant_id, event_id);
CREATE INDEX idx_deliveries_wakeup ON deliveries (status, next_attempt_at);

CREATE TABLE delivery_attempts (
    id UUID PRIMARY KEY,
    delivery_id UUID NOT NULL REFERENCES deliveries (id),
    tenant_id UUID NOT NULL,
    replay_generation INTEGER NOT NULL,
    attempt_no INTEGER NOT NULL,
    status VARCHAR(32) NOT NULL,
    worker_id UUID NOT NULL,
    lease_token UUID NOT NULL,
    lease_expires_at TIMESTAMPTZ NOT NULL,
    http_status INTEGER,
    latency_ms INTEGER,
    error_code VARCHAR(64),
    error_message_sanitized VARCHAR(500),
    started_at TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ,
    CONSTRAINT uq_attempts_generation_no UNIQUE (delivery_id, replay_generation, attempt_no)
);

CREATE INDEX idx_attempts_expired_started ON delivery_attempts (status, lease_expires_at);

CREATE TABLE processed_replays (
    replay_id UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE processed_messages (
    message_id UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE outbox (
    id BIGSERIAL PRIMARY KEY,
    message_id UUID NOT NULL,
    tenant_id UUID NOT NULL,
    exchange VARCHAR(100) NOT NULL,
    routing_key VARCHAR(200) NOT NULL,
    envelope JSONB NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    CONSTRAINT uq_outbox_message_id UNIQUE (message_id)
);

CREATE INDEX idx_outbox_unpublished ON outbox (id) WHERE published_at IS NULL;
