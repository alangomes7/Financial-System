CREATE TABLE cash_accounts (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    channel_type VARCHAR(30) NOT NULL CHECK (
        channel_type IN ('CASH_BOX', 'BANK_ACCOUNT', 'PIX_ACCOUNT', 'CARD_CLEARING', 'OTHER')
    ),
    bank_name VARCHAR(120),
    branch_number VARCHAR(30),
    account_number VARCHAR(50),
    pix_key VARCHAR(255),
    opening_balance NUMERIC(19, 2) NOT NULL DEFAULT 0.00,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID REFERENCES users(id),
    updated_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_cash_accounts_name_lower ON cash_accounts (LOWER(name));

INSERT INTO cash_accounts (id, name, channel_type, opening_balance, is_active) VALUES
    ('20000000-0000-0000-0000-000000000001', 'Caixa Geral', 'CASH_BOX', 0.00, TRUE),
    ('20000000-0000-0000-0000-000000000002', 'Conta Bancária Principal', 'BANK_ACCOUNT', 0.00, TRUE),
    ('20000000-0000-0000-0000-000000000003', 'Conta PIX Principal', 'PIX_ACCOUNT', 0.00, TRUE);

ALTER TABLE payments
    ADD COLUMN cash_account_id UUID REFERENCES cash_accounts(id),
    ADD COLUMN idempotency_key VARCHAR(128),
    ADD COLUMN reversal_reason VARCHAR(500),
    ADD COLUMN reversed_at TIMESTAMPTZ,
    ADD COLUMN reversed_by UUID REFERENCES users(id),
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

CREATE UNIQUE INDEX uq_payments_idempotency_key
    ON payments (idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_payments_direction_status_date
    ON payments (direction, status, payment_date DESC);

CREATE INDEX idx_payments_cash_account_date
    ON payments (cash_account_id, payment_date DESC);

ALTER TABLE payments
    ADD CONSTRAINT chk_payments_reversal_details CHECK (
        status <> 'REVERSED'
        OR (reversal_reason IS NOT NULL AND reversed_at IS NOT NULL AND reversed_by IS NOT NULL)
    );

ALTER TABLE accounts_receivable
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE accounts_payable
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
