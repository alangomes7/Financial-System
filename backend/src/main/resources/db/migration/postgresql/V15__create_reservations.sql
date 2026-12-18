CREATE TABLE reservations (
    id                     UUID           PRIMARY KEY,
    company_id             UUID           NOT NULL,
    customer_id            UUID           NOT NULL,
    reservation_date       TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    expected_delivery_date DATE,
    total_amount           NUMERIC(12, 2) NOT NULL,
    notes                  TEXT,
    status                 VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    delivered_at           TIMESTAMPTZ,
    cancelled_at           TIMESTAMPTZ,
    created_at             TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at             TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_reservations_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reservations_customer_company
        FOREIGN KEY (company_id, customer_id) REFERENCES customers (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_reservations_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT ck_reservations_status
        CHECK (status IN ('PENDING', 'PARTIALLY_PAID', 'FULLY_PAID', 'DELIVERED', 'CANCELLED')),
    CONSTRAINT ck_reservations_total_amount_positive
        CHECK (total_amount > 0),
    CONSTRAINT ck_reservations_delivered_at_consistency
        CHECK (
            (status = 'DELIVERED' AND delivered_at IS NOT NULL)
            OR (status <> 'DELIVERED' AND delivered_at IS NULL)
        ),
    CONSTRAINT ck_reservations_cancelled_at_consistency
        CHECK (
            (status = 'CANCELLED' AND cancelled_at IS NOT NULL)
            OR (status <> 'CANCELLED' AND cancelled_at IS NULL)
        )
);

CREATE INDEX idx_reservations_company_id
    ON reservations (company_id);

CREATE INDEX idx_reservations_company_customer
    ON reservations (company_id, customer_id);

CREATE INDEX idx_reservations_company_status
    ON reservations (company_id, status);

CREATE INDEX idx_reservations_company_date
    ON reservations (company_id, reservation_date DESC);

CREATE TABLE reservation_items (
    id             UUID           PRIMARY KEY,
    company_id     UUID           NOT NULL,
    reservation_id UUID           NOT NULL,
    product_id     UUID           NOT NULL,
    product_name   VARCHAR(150)   NOT NULL,
    quantity       INTEGER        NOT NULL,
    unit_price     NUMERIC(12, 2) NOT NULL,

    CONSTRAINT fk_reservation_items_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reservation_items_reservation_company
        FOREIGN KEY (company_id, reservation_id) REFERENCES reservations (company_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_reservation_items_product_company
        FOREIGN KEY (company_id, product_id) REFERENCES products (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_reservation_items_quantity_positive
        CHECK (quantity > 0),
    CONSTRAINT ck_reservation_items_unit_price_non_negative
        CHECK (unit_price >= 0)
);

CREATE INDEX idx_reservation_items_company_reservation
    ON reservation_items (company_id, reservation_id);

CREATE INDEX idx_reservation_items_company_product
    ON reservation_items (company_id, product_id);

CREATE TABLE reservation_payments (
    id                    UUID           PRIMARY KEY,
    company_id            UUID           NOT NULL,
    reservation_id        UUID           NOT NULL,
    amount                NUMERIC(12, 2) NOT NULL,
    payment_method        VARCHAR(30)    NOT NULL,
    payment_date          TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    status                VARCHAR(20)    NOT NULL DEFAULT 'CONFIRMED',
    transaction_reference VARCHAR(150),
    notes                 TEXT,
    created_at            TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_reservation_payments_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reservation_payments_reservation_company
        FOREIGN KEY (company_id, reservation_id) REFERENCES reservations (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_reservation_payments_amount_positive
        CHECK (amount > 0),
    CONSTRAINT ck_reservation_payments_method
        CHECK (payment_method IN ('PIX', 'CASH', 'CREDIT_CARD', 'DEBIT_CARD', 'BANK_TRANSFER', 'OTHER')),
    CONSTRAINT ck_reservation_payments_status
        CHECK (status IN ('CONFIRMED', 'CANCELLED', 'REFUNDED'))
);

CREATE INDEX idx_reservation_payments_company_id
    ON reservation_payments (company_id);

CREATE INDEX idx_reservation_payments_company_reservation
    ON reservation_payments (company_id, reservation_id);

CREATE INDEX idx_reservation_payments_company_status
    ON reservation_payments (company_id, status);

CREATE INDEX idx_reservation_payments_company_payment_date
    ON reservation_payments (company_id, payment_date DESC);
