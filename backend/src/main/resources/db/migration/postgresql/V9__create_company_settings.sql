CREATE TABLE company_settings (
    id                              UUID        PRIMARY KEY,
    company_id                      UUID        NOT NULL,
    automatic_reminders_enabled     BOOLEAN     NOT NULL DEFAULT FALSE,
    reminder_days_before            INTEGER     NOT NULL DEFAULT 3,
    reminder_days_after             INTEGER     NOT NULL DEFAULT 3,
    max_reminders_per_installment   INTEGER     NOT NULL DEFAULT 3,
    minimum_reminder_interval_days  INTEGER     NOT NULL DEFAULT 2,
    timezone                        VARCHAR(64) NOT NULL DEFAULT 'America/Sao_Paulo',
    created_at                      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                      TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_company_settings_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT uq_company_settings_company_id
        UNIQUE (company_id),
    CONSTRAINT ck_company_settings_days_before_non_negative
        CHECK (reminder_days_before >= 0),
    CONSTRAINT ck_company_settings_days_after_non_negative
        CHECK (reminder_days_after >= 0),
    CONSTRAINT ck_company_settings_max_reminders_positive
        CHECK (max_reminders_per_installment >= 1),
    CONSTRAINT ck_company_settings_min_interval_positive
        CHECK (minimum_reminder_interval_days >= 1)
);

CREATE INDEX idx_company_settings_auto_enabled
    ON company_settings (automatic_reminders_enabled)
    WHERE automatic_reminders_enabled = TRUE;
