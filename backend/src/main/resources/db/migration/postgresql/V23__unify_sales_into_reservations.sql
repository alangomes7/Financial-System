-- =============================================================================
-- V23: Unify Reservation and Sale ("Salle") into a single business entity.
--
-- A Salle is no longer a separate record: it is a lifecycle stage of a
-- Reservation. This migration is NON-DESTRUCTIVE:
--   * existing reservations keep their ids, numbers, items, installments,
--     payments and reconciliation records;
--   * every legacy sale is copied into `reservations` re-using the SAME UUID,
--     so every reference to it (installments, payments, stock movements,
--     credits/debits/adjustments) remains valid;
--   * legacy sale-related tables are renamed to legacy_* (kept for audit),
--     never dropped.
--
-- Lifecycle: PENDING -> CONFIRMED -> SALLE -> COMPLETED, CANCELLED from any
-- non-terminal stage. Payment progress is now a derived financial status and
-- no longer drives the lifecycle status.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. Lifecycle columns on reservations
-- -----------------------------------------------------------------------------
ALTER TABLE reservations DROP CONSTRAINT IF EXISTS ck_reservations_status;
ALTER TABLE reservations DROP CONSTRAINT IF EXISTS ck_reservations_delivered_at_consistency;
ALTER TABLE reservations DROP CONSTRAINT IF EXISTS ck_reservations_total_amount_positive;

ALTER TABLE reservations RENAME COLUMN delivered_at TO completed_at;

ALTER TABLE reservations ADD COLUMN discount_amount    NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE reservations ADD COLUMN payment_day        INTEGER;
ALTER TABLE reservations ADD COLUMN confirmed_at       TIMESTAMPTZ;
ALTER TABLE reservations ADD COLUMN salle_at           TIMESTAMPTZ;
ALTER TABLE reservations ADD COLUMN stock_allocated    BOOLEAN        NOT NULL DEFAULT TRUE;
ALTER TABLE reservations ADD COLUMN legacy_sale_number INTEGER;

-- Map the former payment-driven statuses onto the manual lifecycle.
UPDATE reservations
SET status = CASE status
                 WHEN 'PARTIALLY_PAID' THEN 'CONFIRMED'
                 WHEN 'FULLY_PAID'     THEN 'CONFIRMED'
                 WHEN 'DELIVERED'      THEN 'COMPLETED'
                 ELSE status
             END;

UPDATE reservations SET confirmed_at = updated_at WHERE status = 'CONFIRMED';
UPDATE reservations SET salle_at = completed_at WHERE status = 'COMPLETED';
UPDATE reservations SET stock_allocated = FALSE WHERE status = 'CANCELLED';

-- -----------------------------------------------------------------------------
-- 2. Copy legacy sales into reservations (same UUIDs, renumbered after the
--    company's existing reservations; the original sale number is preserved).
--    DRAFT -> PENDING (stock was never deducted), CONFIRMED -> SALLE,
--    CANCELLED -> CANCELLED.
-- -----------------------------------------------------------------------------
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
INSERT INTO reservations (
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
       n.status = 'CONFIRMED',
       n.sale_number,
       n.created_at,
       n.updated_at
FROM numbered n
LEFT JOIN base b ON b.company_id = n.company_id;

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
-- 3. Reconciliation records now always point at the unified entity.
-- -----------------------------------------------------------------------------
UPDATE customer_credits                   SET source_type = 'RESERVATION' WHERE source_type = 'SALE';
UPDATE customer_debits                    SET source_type = 'RESERVATION' WHERE source_type = 'SALE';
UPDATE payment_reconciliation_adjustments SET source_type = 'RESERVATION' WHERE source_type = 'SALE';
UPDATE customer_credit_applications       SET target_type = 'RESERVATION' WHERE target_type = 'SALE';

-- -----------------------------------------------------------------------------
-- 4. Stock movements reference the unified entity.
-- -----------------------------------------------------------------------------
ALTER TABLE stock_movements DROP CONSTRAINT IF EXISTS fk_stock_movements_sale_company;
ALTER TABLE stock_movements RENAME COLUMN sale_id TO reservation_id;
ALTER INDEX IF EXISTS idx_stock_movements_sale_id RENAME TO idx_stock_movements_reservation_id;
ALTER TABLE stock_movements
    ADD CONSTRAINT fk_stock_movements_reservation_company
        FOREIGN KEY (company_id, reservation_id) REFERENCES reservations (company_id, id) ON DELETE RESTRICT;

-- -----------------------------------------------------------------------------
-- 5. New lifecycle constraints
-- -----------------------------------------------------------------------------
ALTER TABLE reservations
    ADD CONSTRAINT ck_reservations_status
        CHECK (status IN ('PENDING', 'CONFIRMED', 'SALLE', 'COMPLETED', 'CANCELLED'));
ALTER TABLE reservations
    ADD CONSTRAINT ck_reservations_total_amount_non_negative CHECK (total_amount >= 0);
ALTER TABLE reservations
    ADD CONSTRAINT ck_reservations_discount_amount_non_negative CHECK (discount_amount >= 0);
ALTER TABLE reservations
    ADD CONSTRAINT ck_reservations_payment_day
        CHECK (payment_day IS NULL OR (payment_day >= 1 AND payment_day <= 28));
ALTER TABLE reservations
    ADD CONSTRAINT ck_reservations_completed_at_consistency
        CHECK (
            (status = 'COMPLETED' AND completed_at IS NOT NULL)
            OR (status <> 'COMPLETED' AND completed_at IS NULL)
        );
ALTER TABLE reservations
    ADD CONSTRAINT ck_reservations_salle_at_consistency
        CHECK (status NOT IN ('SALLE', 'COMPLETED') OR salle_at IS NOT NULL);

-- -----------------------------------------------------------------------------
-- 6. Status history (audit trail of lifecycle transitions)
-- -----------------------------------------------------------------------------
CREATE TABLE reservation_status_history (
    id             UUID         PRIMARY KEY,
    company_id     UUID         NOT NULL,
    reservation_id UUID         NOT NULL,
    from_status    VARCHAR(20),
    to_status      VARCHAR(20)  NOT NULL,
    changed_by     VARCHAR(255),
    reason         TEXT,
    changed_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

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
SELECT gen_random_uuid(),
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
-- 7. Archive the legacy sale tables (kept for audit, no longer used).
-- -----------------------------------------------------------------------------
ALTER TABLE payments    RENAME TO legacy_payments;
ALTER TABLE installments RENAME TO legacy_installments;
ALTER TABLE sale_items  RENAME TO legacy_sale_items;
ALTER TABLE sales       RENAME TO legacy_sales;
