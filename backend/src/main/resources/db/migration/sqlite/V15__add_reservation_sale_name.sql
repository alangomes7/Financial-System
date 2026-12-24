ALTER TABLE reservations
    ADD COLUMN sale_name VARCHAR(180);

ALTER TABLE reservations
    ADD COLUMN custom_name BOOLEAN NOT NULL DEFAULT FALSE;
