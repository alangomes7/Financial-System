CREATE TABLE whatsapp_integrations (
    id                     UUID         PRIMARY KEY,
    company_id             UUID         NOT NULL,
    waba_id                VARCHAR(100) NOT NULL,
    phone_number_id        VARCHAR(100) NOT NULL,
    display_phone_number   VARCHAR(30),
    encrypted_access_token TEXT         NOT NULL,
    token_expires_at       TIMESTAMPTZ,
    status                 VARCHAR(30)  NOT NULL DEFAULT 'CONNECTED',
    verified_at            TIMESTAMPTZ,
    last_error             TEXT,
    created_at             TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at             TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_whatsapp_integrations_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT uq_whatsapp_integrations_company_id
        UNIQUE (company_id),
    CONSTRAINT uq_whatsapp_integrations_phone_number_id
        UNIQUE (phone_number_id),
    CONSTRAINT ck_whatsapp_integrations_status
        CHECK (status IN ('PENDING', 'CONNECTED', 'DISCONNECTED', 'ERROR'))
);

CREATE INDEX idx_whatsapp_integrations_status
    ON whatsapp_integrations (status);

CREATE TABLE webhook_events (
    id                  UUID         PRIMARY KEY,
    company_id          UUID,
    event_key           VARCHAR(200) NOT NULL,
    provider_name       VARCHAR(50)  NOT NULL DEFAULT 'WHATSAPP_CLOUD',
    event_type          VARCHAR(50)  NOT NULL,
    external_message_id VARCHAR(150),
    payload             TEXT         NOT NULL,
    processing_status   VARCHAR(20)  NOT NULL DEFAULT 'RECEIVED',
    error_message       TEXT,
    received_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    processed_at        TIMESTAMPTZ,

    CONSTRAINT fk_webhook_events_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT uq_webhook_events_event_key
        UNIQUE (event_key),
    CONSTRAINT ck_webhook_events_processing_status
        CHECK (processing_status IN ('RECEIVED', 'PROCESSED', 'IGNORED', 'FAILED'))
);

CREATE INDEX idx_webhook_events_company_received
    ON webhook_events (company_id, received_at DESC);

CREATE INDEX idx_webhook_events_external_message_id
    ON webhook_events (external_message_id)
    WHERE external_message_id IS NOT NULL;
