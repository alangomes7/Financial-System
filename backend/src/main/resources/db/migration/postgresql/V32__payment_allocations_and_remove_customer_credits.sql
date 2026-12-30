ALTER TABLE reservations
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE reservation_payments
    ADD CONSTRAINT uq_reservation_payments_company_and_id
        UNIQUE (company_id, id);

ALTER TABLE reservation_payments
    ADD COLUMN allocation_strategy VARCHAR(20),
    ADD COLUMN remaining_balance_strategy VARCHAR(30);

ALTER TABLE reservation_payments
    ADD CONSTRAINT ck_reservation_payments_allocation_strategy
        CHECK (allocation_strategy IS NULL OR allocation_strategy IN ('PROGRESSIVE', 'REGRESSIVE')),
    ADD CONSTRAINT ck_reservation_payments_remaining_balance_strategy
        CHECK (remaining_balance_strategy IS NULL OR remaining_balance_strategy IN ('KEEP_ON_INSTALLMENT', 'NEXT_INSTALLMENT', 'FINAL_INSTALLMENTS'));

CREATE TABLE payment_allocations (
    id               UUID           PRIMARY KEY,
    company_id       UUID           NOT NULL,
    payment_id       UUID           NOT NULL,
    reservation_id   UUID           NOT NULL,
    installment_id   UUID           NOT NULL,
    allocated_amount NUMERIC(12, 2) NOT NULL,
    allocation_order INTEGER        NOT NULL,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_payment_allocations_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_payment_allocations_payment_company
        FOREIGN KEY (company_id, payment_id) REFERENCES reservation_payments (company_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_payment_allocations_reservation_company
        FOREIGN KEY (company_id, reservation_id) REFERENCES reservations (company_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_payment_allocations_installment_company
        FOREIGN KEY (company_id, installment_id) REFERENCES reservation_installments (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_payment_allocations_payment_installment
        UNIQUE (payment_id, installment_id),
    CONSTRAINT ck_payment_allocations_amount_positive
        CHECK (allocated_amount > 0),
    CONSTRAINT ck_payment_allocations_order_positive
        CHECK (allocation_order > 0)
);

CREATE INDEX idx_payment_allocations_company_payment
    ON payment_allocations (company_id, payment_id);

CREATE INDEX idx_payment_allocations_company_reservation
    ON payment_allocations (company_id, reservation_id);

CREATE INDEX idx_payment_allocations_company_installment
    ON payment_allocations (company_id, installment_id);

INSERT INTO payment_allocations (
    id, company_id, payment_id, reservation_id, installment_id, allocated_amount, allocation_order, created_at
)
SELECT
    gen_random_uuid(),
    company_id,
    id,
    reservation_id,
    reservation_installment_id,
    amount,
    1,
    created_at
FROM reservation_payments
WHERE reservation_installment_id IS NOT NULL;

CREATE TABLE installment_balance_adjustments (
    id                    UUID           PRIMARY KEY,
    company_id            UUID           NOT NULL,
    reservation_id        UUID           NOT NULL,
    payment_id            UUID           NOT NULL,
    source_installment_id UUID           NOT NULL,
    target_installment_id UUID           NOT NULL,
    amount                NUMERIC(12, 2) NOT NULL,
    strategy              VARCHAR(30)    NOT NULL,
    reversed              BOOLEAN        NOT NULL DEFAULT FALSE,
    created_at            TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_installment_balance_adj_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_installment_balance_adj_reservation_company
        FOREIGN KEY (company_id, reservation_id) REFERENCES reservations (company_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_installment_balance_adj_payment_company
        FOREIGN KEY (company_id, payment_id) REFERENCES reservation_payments (company_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_installment_balance_adj_source_inst_company
        FOREIGN KEY (company_id, source_installment_id) REFERENCES reservation_installments (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_installment_balance_adj_target_inst_company
        FOREIGN KEY (company_id, target_installment_id) REFERENCES reservation_installments (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_installment_balance_adj_amount_positive
        CHECK (amount > 0),
    CONSTRAINT ck_installment_balance_adj_strategy
        CHECK (strategy IN ('NEXT_INSTALLMENT', 'FINAL_INSTALLMENTS'))
);

CREATE INDEX idx_installment_balance_adj_company_payment
    ON installment_balance_adjustments (company_id, payment_id);

CREATE INDEX idx_installment_balance_adj_company_reservation
    ON installment_balance_adjustments (company_id, reservation_id);

DROP TABLE IF EXISTS customer_credit_applications;
DROP TABLE IF EXISTS customer_credits;
DROP TABLE IF EXISTS customer_debits;
DROP TABLE IF EXISTS payment_reconciliation_adjustments;
