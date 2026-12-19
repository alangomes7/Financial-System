ALTER TABLE installments
    ADD COLUMN original_amount NUMERIC(12, 2);

UPDATE installments
SET original_amount = amount
WHERE original_amount IS NULL;

ALTER TABLE installments
    ALTER COLUMN original_amount SET NOT NULL;

ALTER TABLE installments
    ADD CONSTRAINT ck_installments_original_amount_non_negative
        CHECK (original_amount >= 0);

ALTER TABLE reservation_installments
    ADD COLUMN original_amount NUMERIC(12, 2);

UPDATE reservation_installments
SET original_amount = amount
WHERE original_amount IS NULL;

ALTER TABLE reservation_installments
    ALTER COLUMN original_amount SET NOT NULL;

ALTER TABLE reservation_installments
    DROP CONSTRAINT IF EXISTS ck_reservation_installments_amount_positive;

ALTER TABLE reservation_installments
    ADD CONSTRAINT ck_reservation_installments_amount_non_negative
        CHECK (amount >= 0);

ALTER TABLE reservation_installments
    ADD CONSTRAINT ck_reservation_installments_original_amount_non_negative
        CHECK (original_amount >= 0);

CREATE TABLE customer_credits (
    id               UUID           PRIMARY KEY,
    company_id       UUID           NOT NULL,
    customer_id      UUID           NOT NULL,
    source_type      VARCHAR(20)    NOT NULL,
    source_id        UUID           NOT NULL,
    original_amount  NUMERIC(12, 2) NOT NULL,
    available_amount NUMERIC(12, 2) NOT NULL,
    consumed_amount  NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    status           VARCHAR(30)    NOT NULL DEFAULT 'AVAILABLE',
    notes            TEXT,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_customer_credits_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_customer_credits_customer_company
        FOREIGN KEY (company_id, customer_id) REFERENCES customers (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_customer_credits_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT uq_customer_credits_source
        UNIQUE (company_id, source_type, source_id),
    CONSTRAINT ck_customer_credits_source_type
        CHECK (source_type IN ('SALE', 'RESERVATION')),
    CONSTRAINT ck_customer_credits_amounts_non_negative
        CHECK (original_amount >= 0 AND available_amount >= 0 AND consumed_amount >= 0),
    CONSTRAINT ck_customer_credits_status
        CHECK (status IN ('AVAILABLE', 'PARTIALLY_CONSUMED', 'CONSUMED', 'REVERSED'))
);

CREATE INDEX idx_customer_credits_company_customer
    ON customer_credits (company_id, customer_id);

CREATE INDEX idx_customer_credits_company_status
    ON customer_credits (company_id, status);

CREATE TABLE customer_credit_applications (
    id                    UUID           PRIMARY KEY,
    company_id            UUID           NOT NULL,
    credit_id             UUID           NOT NULL,
    target_type           VARCHAR(20)    NOT NULL,
    target_id             UUID           NOT NULL,
    target_installment_id UUID,
    amount                NUMERIC(12, 2) NOT NULL,
    applied_at            TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    created_at            TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_customer_credit_apps_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_customer_credit_apps_credit_company
        FOREIGN KEY (company_id, credit_id) REFERENCES customer_credits (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_customer_credit_apps_target_type
        CHECK (target_type IN ('SALE', 'RESERVATION')),
    CONSTRAINT ck_customer_credit_apps_amount_positive
        CHECK (amount > 0)
);

CREATE INDEX idx_customer_credit_apps_company_credit
    ON customer_credit_applications (company_id, credit_id);

CREATE INDEX idx_customer_credit_apps_company_target
    ON customer_credit_applications (company_id, target_type, target_id);

CREATE TABLE customer_debits (
    id                UUID           PRIMARY KEY,
    company_id        UUID           NOT NULL,
    customer_id       UUID           NOT NULL,
    source_type       VARCHAR(20)    NOT NULL,
    source_id         UUID           NOT NULL,
    original_amount   NUMERIC(12, 2) NOT NULL,
    paid_amount       NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    remaining_balance NUMERIC(12, 2) NOT NULL,
    status            VARCHAR(30)    NOT NULL DEFAULT 'OPEN',
    notes             TEXT,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_customer_debits_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_customer_debits_customer_company
        FOREIGN KEY (company_id, customer_id) REFERENCES customers (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_customer_debits_source
        UNIQUE (company_id, source_type, source_id),
    CONSTRAINT ck_customer_debits_source_type
        CHECK (source_type IN ('SALE', 'RESERVATION')),
    CONSTRAINT ck_customer_debits_amounts_non_negative
        CHECK (original_amount >= 0 AND paid_amount >= 0 AND remaining_balance >= 0),
    CONSTRAINT ck_customer_debits_status
        CHECK (status IN ('OPEN', 'PARTIALLY_PAID', 'SETTLED', 'REVERSED'))
);

CREATE INDEX idx_customer_debits_company_customer
    ON customer_debits (company_id, customer_id);

CREATE INDEX idx_customer_debits_company_status
    ON customer_debits (company_id, status);

CREATE TABLE payment_reconciliation_adjustments (
    id              UUID           PRIMARY KEY,
    company_id      UUID           NOT NULL,
    customer_id     UUID           NOT NULL,
    source_type     VARCHAR(20)    NOT NULL,
    source_id       UUID           NOT NULL,
    payment_id      UUID,
    installment_id  UUID,
    adjustment_type VARCHAR(40)    NOT NULL,
    amount          NUMERIC(12, 2) NOT NULL,
    description     TEXT,
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_payment_reconciliation_adj_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_payment_reconciliation_adj_customer_company
        FOREIGN KEY (company_id, customer_id) REFERENCES customers (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_payment_reconciliation_adj_source_type
        CHECK (source_type IN ('SALE', 'RESERVATION')),
    CONSTRAINT ck_payment_reconciliation_adj_type
        CHECK (adjustment_type IN (
            'OVERPAYMENT_APPLIED',
            'UNDERPAYMENT_CARRY_FORWARD',
            'CREDIT_GENERATED',
            'CREDIT_UPDATED',
            'CREDIT_REVERSED',
            'CREDIT_APPLIED',
            'DEBIT_GENERATED',
            'DEBIT_UPDATED',
            'DEBIT_SETTLED',
            'DEBIT_REVERSED'
        ))
);

CREATE INDEX idx_payment_reconciliation_adj_company_customer
    ON payment_reconciliation_adjustments (company_id, customer_id, created_at DESC);

CREATE INDEX idx_payment_reconciliation_adj_company_source
    ON payment_reconciliation_adjustments (company_id, source_type, source_id);
