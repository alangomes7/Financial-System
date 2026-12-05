-- Align schema with frontend workflows (optional supplier on expenses/payables)
-- and add missing indexes and check constraints without mutating V1-V30.

ALTER TABLE expenses
    ALTER COLUMN supplier_id DROP NOT NULL;

ALTER TABLE expenses
    ADD COLUMN IF NOT EXISTS supplier_name VARCHAR(200);

ALTER TABLE accounts_payable
    ALTER COLUMN supplier_id DROP NOT NULL;

ALTER TABLE accounts_payable
    ADD COLUMN IF NOT EXISTS supplier_name VARCHAR(200);

UPDATE expenses e
SET supplier_name = COALESCE(NULLIF(TRIM(s.trade_name), ''), s.legal_name)
FROM suppliers s
WHERE e.supplier_id = s.id
  AND e.company_id = s.company_id
  AND e.supplier_name IS NULL;

UPDATE accounts_payable p
SET supplier_name = COALESCE(NULLIF(TRIM(s.trade_name), ''), s.legal_name)
FROM suppliers s
WHERE p.supplier_id = s.id
  AND p.company_id = s.company_id
  AND p.supplier_name IS NULL;

CREATE INDEX IF NOT EXISTS idx_products_company_active_name
    ON products (company_id, is_active, name);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'chk_products_price_non_negative'
    ) THEN
        ALTER TABLE products
            ADD CONSTRAINT chk_products_price_non_negative CHECK (price >= 0);
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'chk_reminder_attachments_file_size_positive'
    ) THEN
        ALTER TABLE reminder_attachments
            ADD CONSTRAINT chk_reminder_attachments_file_size_positive CHECK (file_size > 0);
    END IF;
END $$;

DROP INDEX IF EXISTS idx_notification_preferences_company_customer;
DROP INDEX IF EXISTS idx_whatsapp_messages_outbox;
