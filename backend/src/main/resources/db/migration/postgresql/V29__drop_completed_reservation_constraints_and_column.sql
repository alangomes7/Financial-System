-- =============================================================================
-- V29: Remove obsolete COMPLETED reservation workflow constraints and the
-- completed_at column while preserving all existing records and timestamps.
--
-- Keeps V28 immutable for databases that already executed V28, while safely
-- migrating any remaining COMPLETED rows on databases that had COMPLETED rows
-- prior to constraint removal.
-- =============================================================================

ALTER TABLE reservations
    DROP CONSTRAINT IF EXISTS ck_reservations_completed_at_consistency;

ALTER TABLE reservations
    DROP CONSTRAINT IF EXISTS ck_reservations_status;

ALTER TABLE reservations
    DROP CONSTRAINT IF EXISTS ck_reservations_salle_at_consistency;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'reservations'
          AND column_name = 'completed_at'
    ) THEN
        EXECUTE '
            UPDATE reservations
            SET status = ''SALLE'',
                salle_at = COALESCE(salle_at, completed_at, updated_at, CURRENT_TIMESTAMP),
                updated_at = CURRENT_TIMESTAMP
            WHERE status = ''COMPLETED''
        ';
    ELSE
        UPDATE reservations
        SET status = 'SALLE',
            salle_at = COALESCE(salle_at, updated_at, CURRENT_TIMESTAMP),
            updated_at = CURRENT_TIMESTAMP
        WHERE status = 'COMPLETED';
    END IF;
END $$;

ALTER TABLE reservations
    DROP COLUMN IF EXISTS completed_at;

ALTER TABLE reservations
    ADD CONSTRAINT ck_reservations_status
        CHECK (status IN ('PENDING', 'CONFIRMED', 'SALLE', 'CANCELLED'));

ALTER TABLE reservations
    ADD CONSTRAINT ck_reservations_salle_at_consistency
        CHECK (status <> 'SALLE' OR salle_at IS NOT NULL);

ALTER TABLE reservation_status_history
    DROP CONSTRAINT IF EXISTS ck_reservation_status_history_to_status;

ALTER TABLE reservation_status_history
    DROP CONSTRAINT IF EXISTS ck_reservation_status_history_from_status;

UPDATE reservation_status_history
SET to_status = 'SALLE'
WHERE to_status = 'COMPLETED';

UPDATE reservation_status_history
SET from_status = 'SALLE'
WHERE from_status = 'COMPLETED';

ALTER TABLE reservation_status_history
    ADD CONSTRAINT ck_reservation_status_history_to_status
        CHECK (to_status IN ('PENDING', 'CONFIRMED', 'SALLE', 'CANCELLED'));

ALTER TABLE reservation_status_history
    ADD CONSTRAINT ck_reservation_status_history_from_status
        CHECK (from_status IS NULL OR from_status IN ('PENDING', 'CONFIRMED', 'SALLE', 'CANCELLED'));
