CREATE TABLE notification_preferences (
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL UNIQUE REFERENCES customers(id),
    email_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    whatsapp_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    opted_out BOOLEAN NOT NULL DEFAULT FALSE,
    email_consent_at TIMESTAMPTZ,
    whatsapp_consent_at TIMESTAMPTZ,
    updated_by UUID REFERENCES users(id),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE reminder_rules (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    day_offset INTEGER NOT NULL,
    event_type VARCHAR(20) NOT NULL CHECK (event_type IN ('BEFORE_DUE', 'DUE_DATE', 'OVERDUE')),
    channel VARCHAR(20) NOT NULL CHECK (channel IN ('EMAIL', 'WHATSAPP')),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_reminder_rules_cycle UNIQUE (day_offset, event_type, channel)
);

CREATE TABLE reminders (
    id UUID PRIMARY KEY,
    receivable_id UUID NOT NULL REFERENCES accounts_receivable(id),
    rule_id UUID REFERENCES reminder_rules(id),
    channel VARCHAR(20) NOT NULL CHECK (channel IN ('EMAIL', 'WHATSAPP')),
    scheduled_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'SENDING', 'SENT', 'FAILED', 'CANCELLED')),
    deduplication_key VARCHAR(300) NOT NULL UNIQUE,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ,
    provider_message_id VARCHAR(255),
    last_error VARCHAR(2000),
    created_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_reminders_queue ON reminders(status, next_attempt_at, scheduled_at);
CREATE INDEX idx_reminders_receivable ON reminders(receivable_id, created_at DESC);

CREATE TABLE reminder_delivery_attempts (
    id UUID PRIMARY KEY,
    reminder_id UUID NOT NULL REFERENCES reminders(id) ON DELETE CASCADE,
    attempted_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('SENT', 'FAILED')),
    provider_message_id VARCHAR(255),
    provider_response VARCHAR(4000),
    failure_reason VARCHAR(2000),
    attempt_number INTEGER NOT NULL
);

CREATE INDEX idx_reminder_attempts_history ON reminder_delivery_attempts(reminder_id, attempted_at DESC);

INSERT INTO reminder_rules (id, name, day_offset, event_type, channel)
VALUES
  (gen_random_uuid(), '3 dias antes do vencimento', -3, 'BEFORE_DUE', 'EMAIL'),
  (gen_random_uuid(), 'No dia do vencimento', 0, 'DUE_DATE', 'EMAIL'),
  (gen_random_uuid(), '3 dias em atraso', 3, 'OVERDUE', 'EMAIL'),
  (gen_random_uuid(), '7 dias em atraso', 7, 'OVERDUE', 'EMAIL');
