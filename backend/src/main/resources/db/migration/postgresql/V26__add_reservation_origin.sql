ALTER TABLE reservations
  ADD COLUMN origin VARCHAR(20) NOT NULL DEFAULT 'RESERVATION'
  CHECK (origin IN ('RESERVATION', 'SALLE'));

UPDATE reservations
   SET origin = 'SALLE'
 WHERE legacy_sale_number IS NOT NULL
   AND status IN ('SALLE', 'COMPLETED');
