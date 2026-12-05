CREATE TABLE whatsapp_integrations (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL UNIQUE REFERENCES companies(id) ON DELETE CASCADE,
    business_account_id VARCHAR(128) NOT NULL,
    phone_number_id VARCHAR(128) NOT NULL,
    display_phone_number VARCHAR(40),
    access_token_ciphertext TEXT NOT NULL,
    token_expires_at TIMESTAMPTZ,
    status VARCHAR(20) NOT NULL CHECK (status IN ('CONNECTED', 'DISCONNECTED', 'ERROR')),
    connected_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_whatsapp_integrations_company_id UNIQUE(company_id, id),
    CONSTRAINT uq_whatsapp_phone_number_id UNIQUE (phone_number_id)
);

CREATE TABLE whatsapp_messages (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    integration_id UUID NOT NULL,
    customer_id UUID NOT NULL,
    sale_id UUID,
    recipient_phone VARCHAR(30) NOT NULL,
    message_type VARCHAR(20) NOT NULL CHECK (message_type IN ('TEXT', 'DOCUMENT', 'IMAGE', 'TEMPLATE')),
    body TEXT,
    status VARCHAR(20) NOT NULL CHECK (status IN ('QUEUED', 'SENT', 'DELIVERED', 'READ', 'FAILED', 'RETRYING')),
    provider_message_id VARCHAR(255),
    idempotency_key VARCHAR(100) NOT NULL,
    error_message VARCHAR(1000),
    retry_count INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ,
    created_by UUID REFERENCES auth_accounts(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sent_at TIMESTAMPTZ,
    CONSTRAINT uq_whatsapp_messages_company_id UNIQUE(company_id, id),
    CONSTRAINT uq_whatsapp_messages_idempotency UNIQUE(company_id, idempotency_key),
    CONSTRAINT fk_whatsapp_messages_company_integration FOREIGN KEY(company_id, integration_id) REFERENCES whatsapp_integrations(company_id, id),
    CONSTRAINT fk_whatsapp_messages_company_customer FOREIGN KEY(company_id, customer_id) REFERENCES customers(company_id, id),
    CONSTRAINT fk_whatsapp_messages_company_sale FOREIGN KEY(company_id, sale_id) REFERENCES sales(company_id, id)
);
CREATE INDEX idx_whatsapp_messages_company_created ON whatsapp_messages(company_id, created_at DESC);
CREATE INDEX idx_whatsapp_messages_provider_id ON whatsapp_messages(provider_message_id) WHERE provider_message_id IS NOT NULL;
CREATE INDEX idx_whatsapp_messages_outbox ON whatsapp_messages(status, next_attempt_at, created_at) WHERE status IN ('QUEUED', 'RETRYING');

CREATE TABLE whatsapp_media (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL,
    message_id UUID NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL CHECK (content_type IN ('application/pdf', 'image/jpeg', 'image/png')),
    file_size BIGINT NOT NULL CHECK (file_size > 0),
    storage_key VARCHAR(255) NOT NULL,
    provider_media_id VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_whatsapp_media_storage_key UNIQUE(company_id, storage_key),
    CONSTRAINT fk_whatsapp_media_company_message FOREIGN KEY(company_id, message_id) REFERENCES whatsapp_messages(company_id, id) ON DELETE CASCADE
);
CREATE INDEX idx_whatsapp_media_company_message ON whatsapp_media(company_id, message_id);

CREATE TABLE whatsapp_message_statuses (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL,
    message_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('SENT', 'DELIVERED', 'READ', 'FAILED')),
    occurred_at TIMESTAMPTZ NOT NULL,
    detail VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_whatsapp_status_company_message FOREIGN KEY(company_id, message_id) REFERENCES whatsapp_messages(company_id, id) ON DELETE CASCADE
);
CREATE INDEX idx_whatsapp_status_company_message ON whatsapp_message_statuses(company_id, message_id, occurred_at);

CREATE TABLE whatsapp_webhook_events (
    id UUID PRIMARY KEY,
    event_key VARCHAR(255) NOT NULL UNIQUE,
    payload JSONB NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed_at TIMESTAMPTZ,
    processing_error VARCHAR(1000)
);
CREATE INDEX idx_whatsapp_webhook_unprocessed ON whatsapp_webhook_events(received_at) WHERE processed_at IS NULL;

CREATE TABLE whatsapp_templates (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    template_name VARCHAR(255) NOT NULL,
    language_code VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'PAUSED')),
    category VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_whatsapp_templates_company_name_language UNIQUE(company_id, template_name, language_code),
    CONSTRAINT uq_whatsapp_templates_company_id UNIQUE(company_id, id)
);
