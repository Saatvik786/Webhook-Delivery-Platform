CREATE TABLE events (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    event_type VARCHAR(200) NOT NULL,
    payload JSONB NOT NULL,
    source VARCHAR(200),
    idempotency_key VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_events_tenant_idempotency UNIQUE (tenant_id, idempotency_key)
);

CREATE INDEX idx_events_tenant_created ON events (tenant_id, created_at DESC);

CREATE TABLE endpoint_status_projections (
    tenant_id UUID NOT NULL,
    endpoint_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL,
    config_version BIGINT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, endpoint_id)
);

CREATE TABLE subscription_projections (
    tenant_id UUID NOT NULL,
    endpoint_id UUID NOT NULL,
    event_type VARCHAR(200) NOT NULL,
    subscription_version BIGINT NOT NULL,
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, endpoint_id, event_type)
);

CREATE INDEX idx_subscription_projections_match
    ON subscription_projections (tenant_id, event_type, deleted);

CREATE TABLE delivery_requests (
    event_id UUID NOT NULL REFERENCES events (id),
    endpoint_id UUID NOT NULL,
    tenant_id UUID NOT NULL,
    replay_generation INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (event_id, endpoint_id, replay_generation)
);

CREATE TABLE delivery_status_projections (
    event_id UUID NOT NULL,
    endpoint_id UUID NOT NULL,
    tenant_id UUID NOT NULL,
    replay_generation INTEGER NOT NULL,
    status VARCHAR(32) NOT NULL,
    attempt_count INTEGER NOT NULL,
    last_http_status INTEGER,
    last_error_code VARCHAR(64),
    updated_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tenant_id, event_id, endpoint_id)
);

CREATE TABLE replay_commands (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    event_id UUID NOT NULL REFERENCES events (id),
    endpoint_id UUID,
    idempotency_key VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_replay_tenant_idempotency UNIQUE (tenant_id, idempotency_key)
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
