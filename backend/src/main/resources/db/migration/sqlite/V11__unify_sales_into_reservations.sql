-- =============================================================================
-- V11 (SQLite / desktop): Unify Reservation and Sale ("Salle") into a single
-- business entity. Mirrors PostgreSQL V23. NON-DESTRUCTIVE: legacy sales are
-- copied into `reservations` re-using the SAME ids and the legacy tables are
-- renamed to legacy_* instead of being dropped.
--
-- SQLite cannot alter CHECK constraints in place, so `reservations` and
-- `stock_movements` are rebuilt using the standard copy/rename procedure with
-- foreign keys temporarily disabled (see the accompanying .conf file).
-- =============================================================================

PRAGMA foreign_keys = OFF;

-- -----------------------------------------------------------------------------
-- 1. Rebuild reservations with the unified lifecycle
-- -----------------------------------------------------------------------------
CREATE TABLE reservations_new (
    id                     VARCHAR(36)    PRIMARY KEY,
    company_id             VARCHAR(36)    NOT NULL,
    customer_id            VARCHAR(36)    NOT NULL,
    reservation_number     INTEGER        NOT NULL CHECK (reservation_number > 0),
    reservation_date       TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expected_delivery_date DATE,
    total_amount           NUMERIC(12, 2) NOT NULL,
    discount_amount        NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    payment_day            INTEGER,
    notes                  TEXT,
    status                 VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    confirmed_at           TIMESTAMP,
    salle_at               TIMESTAMP,
    completed_at           TIMESTAMP,
    cancelled_at           TIMESTAMP,
    stock_allocated        BOOLEAN        NOT NULL DEFAULT 1,
    legacy_sale_number     INTEGER,
    created_at             TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at             TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_reservations_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reservations_customer_company
        FOREIGN KEY (company_id, customer_id) REFERENCES customers (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_reservations_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT ck_reservations_status
        CHECK (status IN ('PENDING', 'CONFIRMED', 'SALLE', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_reservations_total_amount_non_negative
        CHECK (total_amount >= 0),
    CONSTRAINT ck_reservations_discount_amount_non_negative
        CHECK (discount_amount >= 0),
    CONSTRAINT ck_reservations_payment_day
        CHECK (payment_day IS NULL OR (payment_day >= 1 AND payment_day <= 28)),
    CONSTRAINT ck_reservations_completed_at_consistency
        CHECK (
            (status = 'COMPLETED' AND completed_at IS NOT NULL)
            OR (status <> 'COMPLETED' AND completed_at IS NULL)
        ),
    CONSTRAINT ck_reservations_salle_at_consistency
        CHECK (status NOT IN ('SALLE', 'COMPLETED') OR salle_at IS NOT NULL),
    CONSTRAINT ck_reservations_cancelled_at_consistency
        CHECK (
            (status = 'CANCELLED' AND cancelled_at IS NOT NULL)
            OR (status <> 'CANCELLED' AND cancelled_at IS NULL)
        )
);

-- Existing reservations: map payment-driven statuses onto the lifecycle.
INSERT INTO reservations_new (
    id, company_id, customer_id, reservation_number, reservation_date, expected_delivery_date,
    total_amount, discount_amount, payment_day, notes, status,
    confirmed_at, salle_at, completed_at, cancelled_at, stock_allocated, legacy_sale_number,
    created_at, updated_at
)
SELECT id,
       company_id,
       customer_id,
       reservation_number,
       reservation_date,
       expected_delivery_date,
       total_amount,
       0.00,
       NULL,
       notes,
       CASE status
           WHEN 'PARTIALLY_PAID' THEN 'CONFIRMED'
           WHEN 'FULLY_PAID'     THEN 'CONFIRMED'
           WHEN 'DELIVERED'      THEN 'COMPLETED'
           ELSE status
       END,
       CASE WHEN status IN ('PARTIALLY_PAID', 'FULLY_PAID') THEN updated_at END,
       CASE WHEN status = 'DELIVERED' THEN delivered_at END,
       CASE WHEN status = 'DELIVERED' THEN delivered_at END,
       cancelled_at,
       CASE WHEN status = 'CANCELLED' THEN 0 ELSE 1 END,
       NULL,
       created_at,
       updated_at
FROM reservations;

-- Legacy sales: same ids, renumbered after the company's reservations.
-- DRAFT -> PENDING (stock never deducted), CONFIRMED -> SALLE, CANCELLED -> CANCELLED.
WITH base AS (
    SELECT company_id, COALESCE(MAX(reservation_number), 0) AS max_number
    FROM reservations
    GROUP BY company_id
),
numbered AS (
    SELECT s.*,
           ROW_NUMBER() OVER (PARTITION BY s.company_id ORDER BY s.sale_number, s.created_at, s.id) AS seq
    FROM sales s
)
INSERT INTO reservations_new (
    id, company_id, customer_id, reservation_number, reservation_date, expected_delivery_date,
    total_amount, discount_amount, payment_day, notes, status,
    confirmed_at, salle_at, completed_at, cancelled_at, stock_allocated, legacy_sale_number,
    created_at, updated_at
)
SELECT n.id,
       n.company_id,
       n.customer_id,
       COALESCE(b.max_number, 0) + n.seq,
       n.sale_date,
       NULL,
       n.total_amount,
       n.discount_amount,
       n.payment_day,
       n.notes,
       CASE n.status WHEN 'DRAFT' THEN 'PENDING' WHEN 'CONFIRMED' THEN 'SALLE' ELSE 'CANCELLED' END,
       NULL,
       CASE WHEN n.status = 'CONFIRMED' THEN n.updated_at END,
       NULL,
       n.cancelled_at,
       CASE WHEN n.status = 'CONFIRMED' THEN 1 ELSE 0 END,
       n.sale_number,
       n.created_at,
       n.updated_at
FROM numbered n
LEFT JOIN base b ON b.company_id = n.company_id;

DROP TABLE reservations;
ALTER TABLE reservations_new RENAME TO reservations;

CREATE INDEX idx_reservations_company_id ON reservations (company_id);
CREATE INDEX idx_reservations_company_customer ON reservations (company_id, customer_id);
CREATE INDEX idx_reservations_company_status ON reservations (company_id, status);
CREATE INDEX idx_reservations_company_date ON reservations (company_id, reservation_date DESC);
CREATE UNIQUE INDEX uq_reservations_company_reservation_number
    ON reservations (company_id, reservation_number);

-- -----------------------------------------------------------------------------
-- 2. Copy legacy sale children into the unified child tables (same ids)
-- -----------------------------------------------------------------------------
INSERT INTO reservation_items (id, company_id, reservation_id, product_id, product_name, quantity, unit_price)
SELECT id, company_id, sale_id, product_id, product_name, quantity, unit_price
FROM sale_items;

INSERT INTO reservation_installments (
    id, company_id, reservation_id, installment_number, amount, original_amount, due_date, created_at, updated_at
)
SELECT id, company_id, sale_id, installment_number, amount, original_amount, due_date, created_at, updated_at
FROM installments;

INSERT INTO reservation_payments (
    id, company_id, reservation_id, reservation_installment_id, amount, payment_method, payment_date,
    status, transaction_reference, notes, created_at
)
SELECT p.id, p.company_id, i.sale_id, p.installment_id, p.amount, p.payment_method, p.payment_date,
       p.status, p.transaction_reference, p.notes, p.created_at
FROM payments p
JOIN installments i ON i.id = p.installment_id AND i.company_id = p.company_id;

-- -----------------------------------------------------------------------------
-- 3. Reconciliation records point at the unified entity
-- -----------------------------------------------------------------------------
UPDATE customer_credits                   SET source_type = 'RESERVATION' WHERE source_type = 'SALE';
UPDATE customer_debits                    SET source_type = 'RESERVATION' WHERE source_type = 'SALE';
UPDATE payment_reconciliation_adjustments SET source_type = 'RESERVATION' WHERE source_type = 'SALE';
UPDATE customer_credit_applications       SET target_type = 'RESERVATION' WHERE target_type = 'SALE';

-- -----------------------------------------------------------------------------
-- 4. Rebuild stock_movements: sale_id -> reservation_id (FK to reservations)
-- -----------------------------------------------------------------------------
CREATE TABLE stock_movements_new (
    id                VARCHAR(36)  PRIMARY KEY,
    company_id        VARCHAR(36)  NOT NULL,
    product_id        VARCHAR(36)  NOT NULL,
    reservation_id    VARCHAR(36),
    movement_type     VARCHAR(30)  NOT NULL,
    quantity_change   INTEGER      NOT NULL,
    previous_quantity INTEGER      NOT NULL,
    new_quantity      INTEGER      NOT NULL,
    reason            VARCHAR(255),
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_stock_movements_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_stock_movements_product_company
        FOREIGN KEY (company_id, product_id) REFERENCES products (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_stock_movements_reservation_company
        FOREIGN KEY (company_id, reservation_id) REFERENCES reservations (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_stock_movements_type
        CHECK (movement_type IN ('SALE', 'PURCHASE', 'ADJUSTMENT', 'RETURN', 'CANCELLATION')),
    CONSTRAINT ck_stock_movements_quantity_change_non_zero
        CHECK (quantity_change <> 0),
    CONSTRAINT ck_stock_movements_previous_quantity_non_negative
        CHECK (previous_quantity >= 0),
    CONSTRAINT ck_stock_movements_new_quantity_non_negative
        CHECK (new_quantity >= 0),
    CONSTRAINT ck_stock_movements_quantity_math
        CHECK (previous_quantity + quantity_change = new_quantity)
);

INSERT INTO stock_movements_new (
    id, company_id, product_id, reservation_id, movement_type, quantity_change,
    previous_quantity, new_quantity, reason, created_at
)
SELECT id, company_id, product_id, sale_id, movement_type, quantity_change,
       previous_quantity, new_quantity, reason, created_at
FROM stock_movements;

DROP TABLE stock_movements;
ALTER TABLE stock_movements_new RENAME TO stock_movements;

CREATE INDEX idx_stock_movements_company_id ON stock_movements (company_id);
CREATE INDEX idx_stock_movements_company_product_created
    ON stock_movements (company_id, product_id, created_at DESC);
CREATE INDEX idx_stock_movements_company_created ON stock_movements (company_id, created_at DESC);
CREATE INDEX idx_stock_movements_reservation_id
    ON stock_movements (company_id, reservation_id)
    WHERE reservation_id IS NOT NULL;

-- -----------------------------------------------------------------------------
-- 5. Status history (audit trail of lifecycle transitions)
-- -----------------------------------------------------------------------------
CREATE TABLE reservation_status_history (
    id             VARCHAR(36)  PRIMARY KEY,
    company_id     VARCHAR(36)  NOT NULL,
    reservation_id VARCHAR(36)  NOT NULL,
    from_status    VARCHAR(20),
    to_status      VARCHAR(20)  NOT NULL,
    changed_by     VARCHAR(255),
    reason         TEXT,
    changed_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_reservation_status_history_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reservation_status_history_reservation_company
        FOREIGN KEY (company_id, reservation_id) REFERENCES reservations (company_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_reservation_status_history_to_status
        CHECK (to_status IN ('PENDING', 'CONFIRMED', 'SALLE', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_reservation_status_history_from_status
        CHECK (from_status IS NULL OR from_status IN ('PENDING', 'CONFIRMED', 'SALLE', 'COMPLETED', 'CANCELLED'))
);

CREATE INDEX idx_reservation_status_history_company_reservation
    ON reservation_status_history (company_id, reservation_id, changed_at);

INSERT INTO reservation_status_history (id, company_id, reservation_id, from_status, to_status, changed_by, reason, changed_at)
SELECT lower(hex(randomblob(4))) || '-' || lower(hex(randomblob(2))) || '-4'
           || substr(lower(hex(randomblob(2))), 2) || '-'
           || substr('89ab', 1 + (abs(random()) % 4), 1) || substr(lower(hex(randomblob(2))), 2) || '-'
           || lower(hex(randomblob(6))),
       company_id,
       id,
       NULL,
       status,
       'system-migration',
       CASE
           WHEN legacy_sale_number IS NOT NULL
               THEN 'Migrated from legacy sale #' || legacy_sale_number
           ELSE 'Initial status recorded during reservation/salle unification'
       END,
       updated_at
FROM reservations;

-- -----------------------------------------------------------------------------
-- 6. Archive the legacy sale tables (kept for audit, no longer used)
-- -----------------------------------------------------------------------------
ALTER TABLE payments     RENAME TO legacy_payments;
ALTER TABLE installments RENAME TO legacy_installments;
ALTER TABLE sale_items   RENAME TO legacy_sale_items;
ALTER TABLE sales        RENAME TO legacy_sales;

PRAGMA foreign_keys = ON;
