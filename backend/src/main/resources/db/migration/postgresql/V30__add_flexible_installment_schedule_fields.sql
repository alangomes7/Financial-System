-- =============================================================================
-- V30: Support custom installment values and flexible payment schedules.
--
-- Preserves all existing reservations, installments, and payment records:
--   * Existing reservations default to EQUAL mode (their equal schedules remain
--     untouched).
--   * Existing installments default to manual_amount = FALSE and description = NULL,
--     keeping their exact stored amounts without recalculation.
-- =============================================================================

ALTER TABLE reservations
    ADD COLUMN installment_configuration_mode VARCHAR(20) NOT NULL DEFAULT 'EQUAL';

ALTER TABLE reservations
    ADD CONSTRAINT ck_reservations_installment_configuration_mode
        CHECK (installment_configuration_mode IN ('EQUAL', 'CUSTOM'));

ALTER TABLE reservation_installments
    ADD COLUMN manual_amount BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN description VARCHAR(180);
