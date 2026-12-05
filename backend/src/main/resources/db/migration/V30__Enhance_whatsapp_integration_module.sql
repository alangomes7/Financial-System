-- V30__Enhance_whatsapp_integration_module.sql
-- Production-hardening enhancements for multi-tenant WhatsApp Cloud API integration:
-- partial active phone uniqueness, outbox locking & purpose/template columns,
-- media checksum & upload timestamp, status history expansion, webhook retry metadata,
-- template metadata, and 24-hour customer service window tracking.

-- 1. whatsapp_integrations
ALTER TABLE whatsapp_integrations
    ADD COLUMN verified_name VARCHAR(255),
    ADD COLUMN last_error VARCHAR(1000),
    ADD COLUMN disconnected_at TIMESTAMPTZ,
    ADD COLUMN connected_by UUID REFERENCES auth_accounts(id) ON DELETE SET NULL;

ALTER TABLE whatsapp_integrations
    DROP CONSTRAINT IF EXISTS uq_whatsapp_phone_number_id;

CREATE UNIQUE INDEX uq_whatsapp_active_phone_number_id
    ON whatsapp_integrations(phone_number_id)
    WHERE status = 'CONNECTED';

-- 2. whatsapp_messages
ALTER TABLE whatsapp_messages
    ADD COLUMN purpose VARCHAR(30) NOT NULL DEFAULT 'GENERAL'
        CHECK (purpose IN ('GENERAL', 'SALES_STATEMENT', 'PAYMENT_REMINDER', 'PAYMENT_CONFIRMATION', 'TEST')),
    ADD COLUMN template_name VARCHAR(255),
    ADD COLUMN template_language VARCHAR(20),
    ADD COLUMN template_parameters JSONB,
    ADD COLUMN caption VARCHAR(1024),
    ADD COLUMN last_attempt_at TIMESTAMPTZ,
    ADD COLUMN provider_request_started_at TIMESTAMPTZ,
    ADD COLUMN locked_until TIMESTAMPTZ,
    ADD COLUMN ambiguous_outcome BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN delivered_at TIMESTAMPTZ,
    ADD COLUMN read_at TIMESTAMPTZ,
    ADD COLUMN failed_at TIMESTAMPTZ,
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;

CREATE INDEX idx_whatsapp_messages_company_customer
    ON whatsapp_messages(company_id, customer_id, created_at DESC);

CREATE INDEX idx_whatsapp_messages_company_sale
    ON whatsapp_messages(company_id, sale_id, created_at DESC)
    WHERE sale_id IS NOT NULL;

CREATE INDEX idx_whatsapp_messages_company_status
    ON whatsapp_messages(company_id, status, created_at DESC);

CREATE INDEX idx_whatsapp_messages_outbox_lock
    ON whatsapp_messages(status, next_attempt_at, locked_until, created_at)
    WHERE status IN ('QUEUED', 'RETRYING');

-- 3. whatsapp_media
ALTER TABLE whatsapp_media
    ADD COLUMN sha256_checksum VARCHAR(64),
    ADD COLUMN uploaded_to_provider_at TIMESTAMPTZ;

-- 4. whatsapp_message_statuses
ALTER TABLE whatsapp_message_statuses
    DROP CONSTRAINT IF EXISTS whatsapp_message_statuses_status_check;

ALTER TABLE whatsapp_message_statuses
    ADD CONSTRAINT chk_whatsapp_message_statuses_status
        CHECK (status IN ('QUEUED', 'RETRYING', 'SENT', 'DELIVERED', 'READ', 'FAILED'));

ALTER TABLE whatsapp_message_statuses
    ADD COLUMN provider_timestamp TIMESTAMPTZ,
    ADD COLUMN webhook_event_id UUID REFERENCES whatsapp_webhook_events(id) ON DELETE SET NULL;

-- 5. whatsapp_webhook_events
ALTER TABLE whatsapp_webhook_events
    ADD COLUMN phone_number_id VARCHAR(128),
    ADD COLUMN event_type VARCHAR(40),
    ADD COLUMN retry_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN next_retry_at TIMESTAMPTZ;

-- 6. whatsapp_templates
ALTER TABLE whatsapp_templates
    ADD COLUMN provider_template_id VARCHAR(128),
    ADD COLUMN body_preview TEXT,
    ADD COLUMN parameter_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN last_synced_at TIMESTAMPTZ;

-- 7. notification_preferences (24h customer service window & explicit opt-out timestamp)
ALTER TABLE notification_preferences
    ADD COLUMN last_inbound_whatsapp_at TIMESTAMPTZ,
    ADD COLUMN whatsapp_opt_out_at TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_notification_preferences_company_customer
    ON notification_preferences(company_id, customer_id);
