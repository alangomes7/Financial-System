ALTER TABLE sales
    ADD COLUMN sale_number INTEGER NOT NULL DEFAULT 1 CHECK (sale_number > 0);

UPDATE sales
SET sale_number = (
    SELECT COUNT(*)
    FROM sales AS s2
    WHERE s2.company_id = sales.company_id
      AND (
          s2.created_at < sales.created_at
          OR (s2.created_at = sales.created_at AND s2.id <= sales.id)
      )
);

CREATE UNIQUE INDEX uq_sales_company_sale_number
    ON sales (company_id, sale_number);

ALTER TABLE reservations
    ADD COLUMN reservation_number INTEGER NOT NULL DEFAULT 1 CHECK (reservation_number > 0);

UPDATE reservations
SET reservation_number = (
    SELECT COUNT(*)
    FROM reservations AS r2
    WHERE r2.company_id = reservations.company_id
      AND (
          r2.created_at < reservations.created_at
          OR (r2.created_at = reservations.created_at AND r2.id <= reservations.id)
      )
);

CREATE UNIQUE INDEX uq_reservations_company_reservation_number
    ON reservations (company_id, reservation_number);

CREATE TABLE reservation_installments (
    id                 VARCHAR(36)    PRIMARY KEY,
    company_id         VARCHAR(36)    NOT NULL REFERENCES companies (id) ON DELETE RESTRICT,
    reservation_id     VARCHAR(36)    NOT NULL,
    installment_number INTEGER        NOT NULL,
    amount             NUMERIC(12, 2) NOT NULL,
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
    CONSTRAINT ck_reservation_installments_amount_positive
        CHECK (amount > 0)
);

CREATE INDEX idx_reservation_installments_company_reservation_number
    ON reservation_installments (company_id, reservation_id, installment_number);

ALTER TABLE reservation_payments
    ADD COLUMN reservation_installment_id VARCHAR(36) NULL
        REFERENCES reservation_installments (id) ON DELETE RESTRICT;

CREATE INDEX idx_reservation_payments_company_installment
    ON reservation_payments (company_id, reservation_installment_id);
