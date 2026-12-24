-- =============================================================================
-- V17 (SQLite / desktop): Support custom installment values and flexible
-- payment schedules. Mirrors PostgreSQL V30 while preserving all existing
-- reservations, installments, and payment records without recalculating amounts.
-- =============================================================================

ALTER TABLE reservations
    ADD COLUMN installment_configuration_mode VARCHAR(20) NOT NULL DEFAULT 'EQUAL'
        CHECK (installment_configuration_mode IN ('EQUAL', 'CUSTOM'));

ALTER TABLE reservation_installments
    ADD COLUMN manual_amount BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE reservation_installments
    ADD COLUMN description VARCHAR(180);
