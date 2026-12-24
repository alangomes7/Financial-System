-- =============================================================================
-- V16 (SQLite / desktop): Remove the obsolete COMPLETED reservation status and
-- completed_at column while preserving all existing reservations, financial
-- records, status history, and foreign-key relationships.
--
-- Root cause addressed:
--   V11 created `ck_reservations_completed_at_consistency`:
--     CHECK ((status = 'COMPLETED' AND completed_at IS NOT NULL)
--            OR (status <> 'COMPLETED' AND completed_at IS NULL))
--   An in-place `UPDATE reservations SET status = 'SALLE' WHERE status = 'COMPLETED'`
--   leaves `completed_at` non-NULL, violating `ck_reservations_completed_at_consistency`.
--
-- Strategy:
--   1. Execute inside Flyway's single database transaction WITHOUT disabling
--      foreign_keys or CHECK constraints.
--   2. Create `reservations_new` with the clean target schema (`status` restricted
--      to PENDING / CONFIRMED / SALLE / CANCELLED, `completed_at` removed, and
--      `salle_at` backfilled via COALESCE(salle_at, completed_at, updated_at, ...)).
--   3. Recreate dependent child tables pointing to `reservations_new`, copy all
--      rows verbatim (mapping status history COMPLETED -> SALLE), drop old tables
--      in leaf-to-parent order so ON DELETE CASCADE / RESTRICT are satisfied with
--      `PRAGMA foreign_keys = ON`, rename replacement tables back to canonical
--      names (SQLite automatically rewrites child FK targets on RENAME TABLE),
--      and recreate all indexes.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. Replacement `reservations` table (without completed_at or COMPLETED status)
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
    origin                 VARCHAR(20)    NOT NULL DEFAULT 'RESERVATION',
    confirmed_at           TIMESTAMP,
    salle_at               TIMESTAMP,
    cancelled_at           TIMESTAMP,
    stock_allocated        BOOLEAN        NOT NULL DEFAULT 1,
    legacy_sale_number     INTEGER,
    sale_name              VARCHAR(180),
    custom_name            BOOLEAN        NOT NULL DEFAULT FALSE,
    created_at             TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at             TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_reservations_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reservations_customer_company
        FOREIGN KEY (company_id, customer_id) REFERENCES customers (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_reservations_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT ck_reservations_status
        CHECK (status IN ('PENDING', 'CONFIRMED', 'SALLE', 'CANCELLED')),
    CONSTRAINT ck_reservations_origin
        CHECK (origin IN ('RESERVATION', 'SALLE')),
    CONSTRAINT ck_reservations_total_amount_non_negative
        CHECK (total_amount >= 0),
    CONSTRAINT ck_reservations_discount_amount_non_negative
        CHECK (discount_amount >= 0),
    CONSTRAINT ck_reservations_payment_day
        CHECK (payment_day IS NULL OR (payment_day >= 1 AND payment_day <= 28)),
    CONSTRAINT ck_reservations_salle_at_consistency
        CHECK (status <> 'SALLE' OR salle_at IS NOT NULL),
    CONSTRAINT ck_reservations_cancelled_at_consistency
        CHECK (
            (status = 'CANCELLED' AND cancelled_at IS NOT NULL)
            OR (status <> 'CANCELLED' AND cancelled_at IS NULL)
        )
);

INSERT INTO reservations_new (
    id,
    company_id,
    customer_id,
    reservation_number,
    reservation_date,
    expected_delivery_date,
    total_amount,
    discount_amount,
    payment_day,
    notes,
    status,
    origin,
    confirmed_at,
    salle_at,
    cancelled_at,
    stock_allocated,
    legacy_sale_number,
    sale_name,
    custom_name,
    created_at,
    updated_at
)
SELECT
    id,
    company_id,
    customer_id,
    reservation_number,
    reservation_date,
    expected_delivery_date,
    total_amount,
    discount_amount,
    payment_day,
    notes,
    CASE WHEN status = 'COMPLETED' THEN 'SALLE' ELSE status END,
    origin,
    confirmed_at,
    CASE
        WHEN status IN ('SALLE', 'COMPLETED')
            THEN COALESCE(
                salle_at,
                completed_at,
                updated_at,
                created_at,
                CAST(strftime('%s', 'now') AS INTEGER) * 1000
            )
        ELSE salle_at
    END,
    CASE WHEN status = 'CANCELLED' THEN cancelled_at ELSE NULL END,
    stock_allocated,
    legacy_sale_number,
    sale_name,
    COALESCE(custom_name, 0),
    created_at,
    updated_at
FROM reservations;

-- -----------------------------------------------------------------------------
-- 2. Replacement child tables referencing `reservations_new`
-- -----------------------------------------------------------------------------
CREATE TABLE reservation_items_new (
    id             VARCHAR(36)    PRIMARY KEY,
    company_id     VARCHAR(36)    NOT NULL,
    reservation_id VARCHAR(36)    NOT NULL,
    product_id     VARCHAR(36)    NOT NULL,
    product_name   VARCHAR(150)   NOT NULL,
    quantity       INTEGER        NOT NULL,
    unit_price     NUMERIC(12, 2) NOT NULL,

    CONSTRAINT fk_reservation_items_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reservation_items_reservation_company
        FOREIGN KEY (company_id, reservation_id) REFERENCES reservations_new (company_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_reservation_items_product_company
        FOREIGN KEY (company_id, product_id) REFERENCES products (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_reservation_items_quantity_positive
        CHECK (quantity > 0),
    CONSTRAINT ck_reservation_items_unit_price_non_negative
        CHECK (unit_price >= 0)
);

INSERT INTO reservation_items_new (
    id, company_id, reservation_id, product_id, product_name, quantity, unit_price
)
SELECT
    id, company_id, reservation_id, product_id, product_name, quantity, unit_price
FROM reservation_items;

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
        FOREIGN KEY (company_id, reservation_id) REFERENCES reservations_new (company_id, id) ON DELETE RESTRICT,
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
    id, company_id, reservation_id, installment_number, amount, original_amount, due_date, created_at, updated_at
FROM reservation_installments;

CREATE TABLE reservation_payments_new (
    id                         VARCHAR(36)    PRIMARY KEY,
    company_id                 VARCHAR(36)    NOT NULL,
    reservation_id             VARCHAR(36)    NOT NULL,
    reservation_installment_id VARCHAR(36)    NULL REFERENCES reservation_installments_new (id) ON DELETE RESTRICT,
    amount                     NUMERIC(12, 2) NOT NULL,
    payment_method             VARCHAR(30)    NOT NULL,
    payment_date               TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    status                     VARCHAR(20)    NOT NULL DEFAULT 'CONFIRMED',
    transaction_reference      VARCHAR(150),
    notes                      TEXT,
    created_at                 TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_reservation_payments_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reservation_payments_reservation_company
        FOREIGN KEY (company_id, reservation_id) REFERENCES reservations_new (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_reservation_payments_amount_positive
        CHECK (amount > 0),
    CONSTRAINT ck_reservation_payments_method
        CHECK (payment_method IN ('PIX', 'CASH', 'CREDIT_CARD', 'DEBIT_CARD', 'BANK_TRANSFER', 'OTHER')),
    CONSTRAINT ck_reservation_payments_status
        CHECK (status IN ('CONFIRMED', 'CANCELLED', 'REFUNDED'))
);

INSERT INTO reservation_payments_new (
    id, company_id, reservation_id, reservation_installment_id, amount, payment_method,
    payment_date, status, transaction_reference, notes, created_at
)
SELECT
    id, company_id, reservation_id, reservation_installment_id, amount, payment_method,
    payment_date, status, transaction_reference, notes, created_at
FROM reservation_payments;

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
        FOREIGN KEY (company_id, reservation_id) REFERENCES reservations_new (company_id, id) ON DELETE RESTRICT,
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
SELECT
    id, company_id, product_id, reservation_id, movement_type, quantity_change,
    previous_quantity, new_quantity, reason, created_at
FROM stock_movements;

CREATE TABLE reservation_status_history_new (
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
        FOREIGN KEY (company_id, reservation_id) REFERENCES reservations_new (company_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_reservation_status_history_to_status
        CHECK (to_status IN ('PENDING', 'CONFIRMED', 'SALLE', 'CANCELLED')),
    CONSTRAINT ck_reservation_status_history_from_status
        CHECK (from_status IS NULL OR from_status IN ('PENDING', 'CONFIRMED', 'SALLE', 'CANCELLED'))
);

INSERT INTO reservation_status_history_new (
    id, company_id, reservation_id, from_status, to_status, changed_by, reason, changed_at
)
SELECT
    id,
    company_id,
    reservation_id,
    CASE WHEN from_status = 'COMPLETED' THEN 'SALLE' ELSE from_status END,
    CASE WHEN to_status = 'COMPLETED' THEN 'SALLE' ELSE to_status END,
    changed_by,
    reason,
    changed_at
FROM reservation_status_history;

-- -----------------------------------------------------------------------------
-- 3. Drop old tables in leaf-to-parent dependency order (keeps foreign_keys=ON)
-- -----------------------------------------------------------------------------
DROP TABLE reservation_payments;
DROP TABLE reservation_installments;
DROP TABLE reservation_items;
DROP TABLE stock_movements;
DROP TABLE reservation_status_history;
DROP TABLE reservations;

-- -----------------------------------------------------------------------------
-- 4. Rename replacement tables to canonical names (parent-to-leaf order)
-- -----------------------------------------------------------------------------
ALTER TABLE reservations_new RENAME TO reservations;
ALTER TABLE reservation_installments_new RENAME TO reservation_installments;
ALTER TABLE reservation_payments_new RENAME TO reservation_payments;
ALTER TABLE reservation_items_new RENAME TO reservation_items;
ALTER TABLE stock_movements_new RENAME TO stock_movements;
ALTER TABLE reservation_status_history_new RENAME TO reservation_status_history;

-- -----------------------------------------------------------------------------
-- 5. Recreate all indexes on rebuilt tables
-- -----------------------------------------------------------------------------
CREATE INDEX idx_reservations_company_id
    ON reservations (company_id);
CREATE INDEX idx_reservations_company_customer
    ON reservations (company_id, customer_id);
CREATE INDEX idx_reservations_company_status
    ON reservations (company_id, status);
CREATE INDEX idx_reservations_company_date
    ON reservations (company_id, reservation_date DESC);
CREATE UNIQUE INDEX uq_reservations_company_reservation_number
    ON reservations (company_id, reservation_number);

CREATE INDEX idx_reservation_items_company_reservation
    ON reservation_items (company_id, reservation_id);
CREATE INDEX idx_reservation_items_company_product
    ON reservation_items (company_id, product_id);

CREATE INDEX idx_reservation_installments_company_reservation_number
    ON reservation_installments (company_id, reservation_id, installment_number);

CREATE INDEX idx_reservation_payments_company_id
    ON reservation_payments (company_id);
CREATE INDEX idx_reservation_payments_company_reservation
    ON reservation_payments (company_id, reservation_id);
CREATE INDEX idx_reservation_payments_company_status
    ON reservation_payments (company_id, status);
CREATE INDEX idx_reservation_payments_company_payment_date
    ON reservation_payments (company_id, payment_date DESC);
CREATE INDEX idx_reservation_payments_company_installment
    ON reservation_payments (company_id, reservation_installment_id);

CREATE INDEX idx_stock_movements_company_id
    ON stock_movements (company_id);
CREATE INDEX idx_stock_movements_company_product_created
    ON stock_movements (company_id, product_id, created_at DESC);
CREATE INDEX idx_stock_movements_company_created
    ON stock_movements (company_id, created_at DESC);
CREATE INDEX idx_stock_movements_reservation_id
    ON stock_movements (company_id, reservation_id)
    WHERE reservation_id IS NOT NULL;

CREATE INDEX idx_reservation_status_history_company_reservation
    ON reservation_status_history (company_id, reservation_id, changed_at);
