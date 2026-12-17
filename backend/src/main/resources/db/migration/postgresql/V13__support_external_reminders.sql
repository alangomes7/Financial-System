ALTER TABLE reminders
    DROP CONSTRAINT ck_reminders_channel;

ALTER TABLE reminders
    ADD CONSTRAINT ck_reminders_channel
        CHECK (channel IN ('WHATSAPP', 'EXTERNAL', 'EMAIL', 'SMS'));

ALTER TABLE company_settings
    ADD COLUMN default_reminder_channel VARCHAR(20) NOT NULL DEFAULT 'WHATSAPP',
    ADD CONSTRAINT ck_company_settings_default_reminder_channel
        CHECK (default_reminder_channel IN ('WHATSAPP', 'EXTERNAL', 'EMAIL', 'SMS'));
