-- V28__Enhance_reminders_for_whatsapp_and_attachments.sql
-- Extend reminders for customer/sale scoping, WhatsApp messages, full lifecycle statuses,
-- and file attachments stored via tenant-isolated AttachmentStorage.

ALTER TABLE reminders
    ADD COLUMN customer_id UUID,
    ADD COLUMN sale_id UUID,
    ADD COLUMN recipient_phone VARCHAR(30),
    ADD COLUMN message_content TEXT,
    ADD COLUMN sent_at TIMESTAMPTZ;

UPDATE reminders r
SET sale_id = ar.sale_id,
    customer_id = ar.customer_id
FROM accounts_receivable ar
WHERE r.receivable_id = ar.id
  AND r.company_id = ar.company_id;

ALTER TABLE reminders
    ALTER COLUMN customer_id SET NOT NULL,
    ALTER COLUMN sale_id SET NOT NULL,
    ALTER COLUMN receivable_id DROP NOT NULL;

ALTER TABLE reminders
    ADD CONSTRAINT fk_reminders_company_customer
        FOREIGN KEY (company_id, customer_id) REFERENCES customers(company_id, id),
    ADD CONSTRAINT fk_reminders_company_sale
        FOREIGN KEY (company_id, sale_id) REFERENCES sales(company_id, id);

ALTER TABLE reminders DROP CONSTRAINT IF EXISTS reminders_status_check;
ALTER TABLE reminders
    ADD CONSTRAINT chk_reminders_status
        CHECK (status IN ('DRAFT', 'PENDING', 'SENDING', 'SENT', 'DELIVERED', 'READ', 'FAILED', 'CANCELLED'));

ALTER TABLE reminder_delivery_attempts DROP CONSTRAINT IF EXISTS reminder_delivery_attempts_status_check;
ALTER TABLE reminder_delivery_attempts
    ADD CONSTRAINT chk_reminder_delivery_attempts_status
        CHECK (status IN ('SENT', 'DELIVERED', 'READ', 'FAILED'));

CREATE INDEX idx_reminders_company_customer_created
    ON reminders (company_id, customer_id, created_at DESC);

CREATE INDEX idx_reminders_company_sale_created
    ON reminders (company_id, sale_id, created_at DESC);

CREATE INDEX idx_reminders_provider_message_id
    ON reminders (provider_message_id)
    WHERE provider_message_id IS NOT NULL;

CREATE TABLE reminder_attachments (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL REFERENCES companies(id),
    reminder_id UUID NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size BIGINT NOT NULL,
    storage_key VARCHAR(255) NOT NULL UNIQUE,
    whatsapp_media_id VARCHAR(255),
    whatsapp_message_id VARCHAR(255),
    uploaded_by UUID REFERENCES auth_accounts(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_reminder_attachments_company_reminder
        FOREIGN KEY (company_id, reminder_id) REFERENCES reminders(company_id, id) ON DELETE CASCADE
);

CREATE INDEX idx_reminder_attachments_company_reminder
    ON reminder_attachments (company_id, reminder_id, created_at ASC);
