ALTER TABLE sales
    ADD COLUMN sale_number INTEGER;

WITH numbered_sales AS (
    SELECT id,
           ROW_NUMBER() OVER (PARTITION BY company_id ORDER BY created_at ASC, id ASC) AS seq
    FROM sales
)
UPDATE sales
SET sale_number = numbered_sales.seq
FROM numbered_sales
WHERE sales.id = numbered_sales.id;

ALTER TABLE sales
    ALTER COLUMN sale_number SET NOT NULL;

ALTER TABLE sales
    ADD CONSTRAINT uq_sales_company_sale_number UNIQUE (company_id, sale_number);

ALTER TABLE sales
    ADD CONSTRAINT ck_sales_sale_number_positive CHECK (sale_number > 0);

ALTER TABLE reservations
    ADD COLUMN reservation_number INTEGER;

WITH numbered_reservations AS (
    SELECT id,
           ROW_NUMBER() OVER (PARTITION BY company_id ORDER BY created_at ASC, id ASC) AS seq
    FROM reservations
)
UPDATE reservations
SET reservation_number = numbered_reservations.seq
FROM numbered_reservations
WHERE reservations.id = numbered_reservations.id;

ALTER TABLE reservations
    ALTER COLUMN reservation_number SET NOT NULL;

ALTER TABLE reservations
    ADD CONSTRAINT uq_reservations_company_reservation_number UNIQUE (company_id, reservation_number);

ALTER TABLE reservations
    ADD CONSTRAINT ck_reservations_reservation_number_positive CHECK (reservation_number > 0);

CREATE TABLE reservation_installments (
    id                 UUID           PRIMARY KEY,
    company_id         UUID           NOT NULL,
    reservation_id     UUID           NOT NULL,
    installment_number INTEGER        NOT NULL,
    amount             NUMERIC(12, 2) NOT NULL,
    due_date           DATE,
    created_at         TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_reservation_installments_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reservation_installments_reservation_company
        FOREIGN KEY (company_id, reservation_id) REFERENCES reservations (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_reservation_installments_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT uq_reservation_installments_number
        UNIQUE (reservation_id, installment_number),
    CONSTRAINT ck_reservation_installments_number_positive
        CHECK (installment_number > 0),
    CONSTRAINT ck_reservation_installments_amount_positive
        CHECK (amount > 0)
);

CREATE INDEX idx_reservation_installments_company_reservation_number
    ON reservation_installments (company_id, reservation_id, installment_number);

ALTER TABLE reservation_payments
    ADD COLUMN reservation_installment_id UUID NULL;

ALTER TABLE reservation_payments
    ADD CONSTRAINT fk_reservation_payments_installment_company
        FOREIGN KEY (company_id, reservation_installment_id)
            REFERENCES reservation_installments (company_id, id) ON DELETE RESTRICT;

CREATE INDEX idx_reservation_payments_company_installment
    ON reservation_payments (company_id, reservation_installment_id);
