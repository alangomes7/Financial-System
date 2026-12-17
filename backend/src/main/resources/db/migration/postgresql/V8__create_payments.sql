CREATE TABLE payments (
    id                    UUID           PRIMARY KEY,
    company_id            UUID           NOT NULL,
    installment_id        UUID           NOT NULL,
    amount                NUMERIC(12, 2) NOT NULL,
    payment_method        VARCHAR(30)    NOT NULL,
    payment_date          TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    status                VARCHAR(20)    NOT NULL DEFAULT 'CONFIRMED',
    transaction_reference VARCHAR(150),
    notes                 TEXT,
    created_at            TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_payments_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_payments_installment_company
        FOREIGN KEY (company_id, installment_id) REFERENCES installments (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_payments_amount_positive
        CHECK (amount > 0),
    CONSTRAINT ck_payments_method
        CHECK (payment_method IN ('PIX', 'CASH', 'CREDIT_CARD', 'DEBIT_CARD', 'BANK_TRANSFER', 'OTHER')),
    CONSTRAINT ck_payments_status
        CHECK (status IN ('CONFIRMED', 'CANCELLED', 'REFUNDED'))
);

CREATE INDEX idx_payments_company_id
    ON payments (company_id);

CREATE INDEX idx_payments_company_installment
    ON payments (company_id, installment_id);

CREATE INDEX idx_payments_company_status
    ON payments (company_id, status);

CREATE INDEX idx_payments_company_payment_date
    ON payments (company_id, payment_date DESC);
