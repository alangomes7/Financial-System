CREATE TABLE reminders (
    id                  UUID         PRIMARY KEY,
    company_id          UUID         NOT NULL,
    customer_id         UUID         NOT NULL,
    installment_id      UUID,
    channel             VARCHAR(20)  NOT NULL DEFAULT 'WHATSAPP',
    trigger_type        VARCHAR(20)  NOT NULL,
    status              VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    message             TEXT         NOT NULL,
    scheduled_at        TIMESTAMPTZ,
    sent_at             TIMESTAMPTZ,
    delivered_at        TIMESTAMPTZ,
    read_at             TIMESTAMPTZ,
    cancelled_at        TIMESTAMPTZ,
    external_message_id VARCHAR(150),
    error_message       TEXT,
    retry_count         INTEGER      NOT NULL DEFAULT 0,
    max_retries         INTEGER      NOT NULL DEFAULT 3,
    next_retry_at       TIMESTAMPTZ,
    idempotency_key     VARCHAR(150),
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_reminders_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reminders_customer_company
        FOREIGN KEY (company_id, customer_id) REFERENCES customers (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_reminders_installment_company
        FOREIGN KEY (company_id, installment_id) REFERENCES installments (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_reminders_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT ck_reminders_channel
        CHECK (channel IN ('WHATSAPP', 'EMAIL', 'SMS')),
    CONSTRAINT ck_reminders_trigger_type
        CHECK (trigger_type IN ('MANUAL', 'AUTOMATIC')),
    CONSTRAINT ck_reminders_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'DELIVERED', 'READ', 'FAILED', 'CANCELLED')),
    CONSTRAINT ck_reminders_retries_non_negative
        CHECK (retry_count >= 0 AND max_retries >= 0)
);

CREATE UNIQUE INDEX uq_reminders_company_idempotency_key
    ON reminders (company_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_reminders_company_status_scheduled
    ON reminders (company_id, status, scheduled_at);

CREATE INDEX idx_reminders_company_customer
    ON reminders (company_id, customer_id);

CREATE INDEX idx_reminders_company_installment
    ON reminders (company_id, installment_id)
    WHERE installment_id IS NOT NULL;

CREATE INDEX idx_reminders_dispatch_queue
    ON reminders (status, scheduled_at, next_retry_at);

CREATE TABLE reminder_attachments (
    id          UUID         PRIMARY KEY,
    company_id  UUID         NOT NULL,
    reminder_id UUID         NOT NULL,
    file_name   VARCHAR(255) NOT NULL,
    file_url    TEXT         NOT NULL,
    file_type   VARCHAR(100) NOT NULL,
    file_size   BIGINT       NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_reminder_attachments_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reminder_attachments_reminder_company
        FOREIGN KEY (company_id, reminder_id) REFERENCES reminders (company_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_reminder_attachments_file_size_positive
        CHECK (file_size > 0)
);

CREATE INDEX idx_reminder_attachments_company_reminder
    ON reminder_attachments (company_id, reminder_id);
