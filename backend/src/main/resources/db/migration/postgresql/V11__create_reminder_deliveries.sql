CREATE TABLE reminder_deliveries (
    id                  UUID         PRIMARY KEY,
    company_id          UUID         NOT NULL,
    reminder_id         UUID         NOT NULL,
    attempt_number      INTEGER      NOT NULL,
    provider_name       VARCHAR(50)  NOT NULL,
    status              VARCHAR(20)  NOT NULL,
    external_message_id VARCHAR(150),
    provider_response   TEXT,
    error_message       TEXT,
    retryable           BOOLEAN      NOT NULL DEFAULT FALSE,
    attempted_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    delivered_at        TIMESTAMPTZ,
    read_at             TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_reminder_deliveries_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reminder_deliveries_reminder_company
        FOREIGN KEY (company_id, reminder_id) REFERENCES reminders (company_id, id) ON DELETE CASCADE,
    CONSTRAINT uq_reminder_deliveries_attempt
        UNIQUE (reminder_id, attempt_number),
    CONSTRAINT ck_reminder_deliveries_attempt_positive
        CHECK (attempt_number > 0),
    CONSTRAINT ck_reminder_deliveries_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'DELIVERED', 'READ', 'FAILED', 'CANCELLED'))
);

CREATE INDEX idx_reminder_deliveries_company_reminder_attempt
    ON reminder_deliveries (company_id, reminder_id, attempt_number DESC);

CREATE INDEX idx_reminder_deliveries_external_message_id
    ON reminder_deliveries (external_message_id)
    WHERE external_message_id IS NOT NULL;
