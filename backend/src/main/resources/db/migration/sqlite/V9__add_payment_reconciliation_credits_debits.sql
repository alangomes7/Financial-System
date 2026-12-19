ALTER TABLE installments
    ADD COLUMN original_amount NUMERIC(12, 2);

UPDATE installments
SET original_amount = amount
WHERE original_amount IS NULL;

PRAGMA foreign_keys = OFF;

CREATE TABLE reservation_installments_new (
    id                 VARCHAR(36)    PRIMARY KEY,
    company_id         VARCHAR(36)    NOT NULL REFERENCES companies (id) ON DELETE RESTRICT,
    reservation_id     VARCHAR(36)    NOT NULL,
    installment_number INTEGER        NOT NULL,
    amount             NUMERIC(12, 2) NOT NULL,
    original_amount    NUMERIC(12, 2) NOT NULL,
    due_date           DATE,
    created_at         TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_reservation_installments_reservation_company
        FOREIGN KEY (company_id, reservation_id) REFERENCES reservations (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_reservation_installments_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT uq_reservation_installments_number
        UNIQUE (reservation_id, installment_number),
    CONSTRAINT ck_reservation_installments_number_positive
        CHECK (installment_number > 0),
    CONSTRAINT ck_reservation_installments_amount_non_negative
        CHECK (amount >= 0),
    CONSTRAINT ck_reservation_installments_original_amount_non_negative
        CHECK (original_amount >= 0)
);

INSERT INTO reservation_installments_new (
    id, company_id, reservation_id, installment_number, amount, original_amount, due_date, created_at, updated_at
)
SELECT
    id, company_id, reservation_id, installment_number, amount, amount, due_date, created_at, updated_at
FROM reservation_installments;

DROP TABLE reservation_installments;

ALTER TABLE reservation_installments_new RENAME TO reservation_installments;

CREATE INDEX idx_reservation_installments_company_reservation_number
    ON reservation_installments (company_id, reservation_id, installment_number);

PRAGMA foreign_keys = ON;

CREATE TABLE customer_credits (
    id               VARCHAR(36)    PRIMARY KEY,
    company_id       VARCHAR(36)    NOT NULL,
    customer_id      VARCHAR(36)    NOT NULL,
    source_type      VARCHAR(20)    NOT NULL,
    source_id        VARCHAR(36)    NOT NULL,
    original_amount  NUMERIC(12, 2) NOT NULL,
    available_amount NUMERIC(12, 2) NOT NULL,
    consumed_amount  NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    status           VARCHAR(30)    NOT NULL DEFAULT 'AVAILABLE',
    notes            TEXT,
    created_at       TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,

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
    id                    VARCHAR(36)    PRIMARY KEY,
    company_id            VARCHAR(36)    NOT NULL,
    credit_id             VARCHAR(36)    NOT NULL,
    target_type           VARCHAR(20)    NOT NULL,
    target_id             VARCHAR(36)    NOT NULL,
    target_installment_id VARCHAR(36),
    amount                NUMERIC(12, 2) NOT NULL,
    applied_at            TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at            TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,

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
    id                VARCHAR(36)    PRIMARY KEY,
    company_id        VARCHAR(36)    NOT NULL,
    customer_id       VARCHAR(36)    NOT NULL,
    source_type       VARCHAR(20)    NOT NULL,
    source_id         VARCHAR(36)    NOT NULL,
    original_amount   NUMERIC(12, 2) NOT NULL,
    paid_amount       NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    remaining_balance NUMERIC(12, 2) NOT NULL,
    status            VARCHAR(30)    NOT NULL DEFAULT 'OPEN',
    notes             TEXT,
    created_at        TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,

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
    id              VARCHAR(36)    PRIMARY KEY,
    company_id      VARCHAR(36)    NOT NULL,
    customer_id     VARCHAR(36)    NOT NULL,
    source_type     VARCHAR(20)    NOT NULL,
    source_id       VARCHAR(36)    NOT NULL,
    payment_id      VARCHAR(36),
    installment_id  VARCHAR(36),
    adjustment_type VARCHAR(40)    NOT NULL,
    amount          NUMERIC(12, 2) NOT NULL,
    description     TEXT,
    created_at      TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,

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
