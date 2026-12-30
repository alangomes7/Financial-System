-- =============================================================================
-- V33 (PostgreSQL): Allow flexible installment due days from 1 to 31.
-- Preserves all existing reservation and installment records untouched.
-- =============================================================================

ALTER TABLE reservations
    DROP CONSTRAINT IF EXISTS ck_reservations_payment_day;

ALTER TABLE reservations
    ADD CONSTRAINT ck_reservations_payment_day
    CHECK (payment_day IS NULL OR (payment_day >= 1 AND payment_day <= 31));
