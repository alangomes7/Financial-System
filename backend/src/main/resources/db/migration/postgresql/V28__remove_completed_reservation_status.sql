-- Safely migrate existing COMPLETED reservation records to SALLE,
-- preserving all payment history and financial data.
UPDATE reservations
SET status = 'SALLE',
    salle_at = COALESCE(salle_at, completed_at, updated_at, CURRENT_TIMESTAMP),
    updated_at = CURRENT_TIMESTAMP
WHERE status = 'COMPLETED';

UPDATE reservation_status_history
SET to_status = 'SALLE'
WHERE to_status = 'COMPLETED';

UPDATE reservation_status_history
SET from_status = 'SALLE'
WHERE from_status = 'COMPLETED';
