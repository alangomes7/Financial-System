-- V22__Create_auth_accounts_and_multi_company_schema.sql
-- Transition from single-company + users/roles/CUSTOMER to two-account model:
-- SYSTEM_ADMINISTRATOR and COMPANY.

ALTER TABLE companies
    DROP CONSTRAINT IF EXISTS chk_companies_singleton,
    DROP CONSTRAINT IF EXISTS companies_singleton_key_key,
    DROP COLUMN IF EXISTS singleton_key;

ALTER TABLE companies
    ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN updated_at TIMESTAMPTZ,
    ADD COLUMN deactivated_at TIMESTAMPTZ;

CREATE INDEX idx_companies_is_active ON companies(is_active);
CREATE INDEX idx_companies_display_name ON companies(display_name);

CREATE TABLE auth_accounts (
    id UUID PRIMARY KEY,
    account_type VARCHAR(32) NOT NULL CHECK (account_type IN ('SYSTEM_ADMINISTRATOR', 'COMPANY')),
    company_id UUID UNIQUE REFERENCES companies(id),
    display_name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ,
    CONSTRAINT chk_auth_accounts_type_company CHECK (
        (account_type = 'SYSTEM_ADMINISTRATOR' AND company_id IS NULL)
        OR (account_type = 'COMPANY' AND company_id IS NOT NULL)
    )
);

CREATE UNIQUE INDEX uq_auth_accounts_email_lower ON auth_accounts (LOWER(email));
CREATE INDEX idx_auth_accounts_type_active ON auth_accounts (account_type, is_active);

DELETE FROM refresh_tokens;

DROP INDEX IF EXISTS idx_refresh_tokens_user_id;

ALTER TABLE refresh_tokens
    DROP COLUMN user_id CASCADE,
    ADD COLUMN account_id UUID NOT NULL REFERENCES auth_accounts(id) ON DELETE CASCADE;

CREATE INDEX idx_refresh_tokens_account_id ON refresh_tokens(account_id);

DO $$
DECLARE
    fk RECORD;
BEGIN
    FOR fk IN
        SELECT conname
        FROM pg_constraint
        WHERE conrelid = 'audit_events'::regclass
          AND contype = 'f'
          AND confrelid = 'users'::regclass
    LOOP
        EXECUTE format('ALTER TABLE audit_events DROP CONSTRAINT %I', fk.conname);
    END LOOP;
END $$;

DELETE FROM audit_events;

ALTER TABLE audit_events
    ADD COLUMN company_id UUID REFERENCES companies(id) ON DELETE SET NULL,
    ADD COLUMN actor_type VARCHAR(32) CHECK (actor_type IS NULL OR actor_type IN ('SYSTEM_ADMINISTRATOR', 'COMPANY')),
    ADD CONSTRAINT fk_audit_events_actor_account
        FOREIGN KEY (actor_id) REFERENCES auth_accounts(id) ON DELETE SET NULL;

CREATE INDEX idx_audit_events_company_occurred_at
    ON audit_events (company_id, occurred_at DESC);
