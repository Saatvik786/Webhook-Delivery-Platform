CREATE TABLE tenant_contacts (
    tenant_id UUID PRIMARY KEY,
    email VARCHAR(320) NOT NULL,
    tenant_name VARCHAR(200),
    tenant_slug VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE notification_log (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    event_id UUID NOT NULL,
    endpoint_id UUID NOT NULL,
    replay_generation INTEGER NOT NULL,
    message_id UUID NOT NULL,
    email_to VARCHAR(320),
    status VARCHAR(32) NOT NULL,
    error_code VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_notification_log_delivery UNIQUE (tenant_id, event_id, endpoint_id, replay_generation)
);

CREATE INDEX idx_notification_log_tenant ON notification_log (tenant_id, created_at DESC);

CREATE TABLE processed_messages (
    message_id UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL
);
