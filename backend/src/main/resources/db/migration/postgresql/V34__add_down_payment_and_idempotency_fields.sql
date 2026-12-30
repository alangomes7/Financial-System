ALTER TABLE reservations
    ADD COLUMN client_request_id VARCHAR(64);

CREATE UNIQUE INDEX uq_reservations_company_client_request_id
    ON reservations (company_id, client_request_id)
    WHERE client_request_id IS NOT NULL;

ALTER TABLE reservation_payments
    ADD COLUMN down_payment BOOLEAN NOT NULL DEFAULT FALSE;

CREATE UNIQUE INDEX uq_reservation_payments_single_confirmed_down_payment
    ON reservation_payments (company_id, reservation_id)
    WHERE down_payment = TRUE AND status = 'CONFIRMED';
