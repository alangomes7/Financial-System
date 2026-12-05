ALTER TABLE whatsapp_integrations
    ADD COLUMN IF NOT EXISTS business_account_name VARCHAR(255),
    ADD COLUMN IF NOT EXISTS business_account_status VARCHAR(60),
    ADD COLUMN IF NOT EXISTS webhook_subscribed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS last_verified_at TIMESTAMPTZ;
