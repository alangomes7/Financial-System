-- =============================================================================
-- V20 (SQLite / desktop): Allow flexible installment due days from 1 to 31.
-- Mirrors PostgreSQL V33 while preserving all existing reservations,
-- columns (including installment_configuration_mode and version), and data.
--
-- SQLite cannot alter CHECK constraints in place, so `reservations` is rebuilt
-- with foreign keys temporarily disabled (see accompanying .conf file).
-- =============================================================================

PRAGMA foreign_keys = OFF;

CREATE TABLE reservations_new (
    id                             VARCHAR(36)    PRIMARY KEY,
    company_id                     VARCHAR(36)    NOT NULL,
    customer_id                    VARCHAR(36)    NOT NULL,
    reservation_number             INTEGER        NOT NULL CHECK (reservation_number > 0),
    reservation_date               TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expected_delivery_date         DATE,
    total_amount                   NUMERIC(12, 2) NOT NULL,
    discount_amount                NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    payment_day                    INTEGER,
    notes                          TEXT,
    status                         VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    origin                         VARCHAR(20)    NOT NULL DEFAULT 'RESERVATION',
    confirmed_at                   TIMESTAMP,
    salle_at                       TIMESTAMP,
    cancelled_at                   TIMESTAMP,
    stock_allocated                BOOLEAN        NOT NULL DEFAULT 1,
    legacy_sale_number             INTEGER,
    sale_name                      VARCHAR(180),
    custom_name                    BOOLEAN        NOT NULL DEFAULT FALSE,
    created_at                     TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                     TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    installment_configuration_mode VARCHAR(20)    NOT NULL DEFAULT 'EQUAL',
    version                        BIGINT         NOT NULL DEFAULT 0,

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
        CHECK (payment_day IS NULL OR (payment_day >= 1 AND payment_day <= 31)),
    CONSTRAINT ck_reservations_salle_at_consistency
        CHECK (status <> 'SALLE' OR salle_at IS NOT NULL),
    CONSTRAINT ck_reservations_cancelled_at_consistency
        CHECK (
            (status = 'CANCELLED' AND cancelled_at IS NOT NULL)
            OR (status <> 'CANCELLED' AND cancelled_at IS NULL)
        ),
    CONSTRAINT ck_reservations_installment_configuration_mode
        CHECK (installment_configuration_mode IN ('EQUAL', 'CUSTOM'))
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
    updated_at,
    installment_configuration_mode,
    version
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
    updated_at,
    installment_configuration_mode,
    version
FROM reservations;

DROP TABLE reservations;

ALTER TABLE reservations_new RENAME TO reservations;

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

PRAGMA foreign_keys = ON;
