CREATE TABLE endpoints (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    url VARCHAR(2048) NOT NULL,
    description VARCHAR(500),
    secret_ciphertext BYTEA NOT NULL,
    secret_iv BYTEA NOT NULL,
    secret_tag BYTEA NOT NULL,
    key_version INTEGER NOT NULL,
    config_version BIGINT NOT NULL,
    secret_version BIGINT NOT NULL,
    subscription_version BIGINT NOT NULL,
    status VARCHAR(32) NOT NULL,
    timeout_ms INTEGER NOT NULL,
    max_retries INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_endpoints_tenant_id ON endpoints (tenant_id);
CREATE INDEX idx_endpoints_tenant_status ON endpoints (tenant_id, status);

CREATE TABLE subscriptions (
    id UUID PRIMARY KEY,
    endpoint_id UUID NOT NULL REFERENCES endpoints (id),
    tenant_id UUID NOT NULL,
    event_type VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_subscriptions_endpoint_event UNIQUE (endpoint_id, event_type)
);

CREATE INDEX idx_subscriptions_tenant_endpoint ON subscriptions (tenant_id, endpoint_id);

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
