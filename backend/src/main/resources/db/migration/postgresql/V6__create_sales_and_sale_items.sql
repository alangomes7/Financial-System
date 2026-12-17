CREATE TABLE sales (
    id              UUID           PRIMARY KEY,
    company_id      UUID           NOT NULL,
    customer_id     UUID           NOT NULL,
    sale_date       TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    total_amount    NUMERIC(12, 2) NOT NULL,
    discount_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    notes           TEXT,
    status          VARCHAR(20)    NOT NULL DEFAULT 'DRAFT',
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    cancelled_at    TIMESTAMPTZ,

    CONSTRAINT fk_sales_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_sales_customer_company
        FOREIGN KEY (company_id, customer_id) REFERENCES customers (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_sales_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT ck_sales_status
        CHECK (status IN ('DRAFT', 'CONFIRMED', 'CANCELLED')),
    CONSTRAINT ck_sales_total_amount_non_negative
        CHECK (total_amount >= 0),
    CONSTRAINT ck_sales_discount_amount_non_negative
        CHECK (discount_amount >= 0),
    CONSTRAINT ck_sales_cancelled_at_consistency
        CHECK (
            (status = 'CANCELLED' AND cancelled_at IS NOT NULL)
            OR (status <> 'CANCELLED' AND cancelled_at IS NULL)
        )
);

CREATE INDEX idx_sales_company_id
    ON sales (company_id);

CREATE INDEX idx_sales_company_customer
    ON sales (company_id, customer_id);

CREATE INDEX idx_sales_company_status
    ON sales (company_id, status);

CREATE INDEX idx_sales_company_sale_date
    ON sales (company_id, sale_date DESC);

CREATE TABLE sale_items (
    id           UUID           PRIMARY KEY,
    company_id   UUID           NOT NULL,
    sale_id      UUID           NOT NULL,
    product_id   UUID           NOT NULL,
    product_name VARCHAR(150)   NOT NULL,
    quantity     INTEGER        NOT NULL,
    unit_price   NUMERIC(12, 2) NOT NULL,
    subtotal     NUMERIC(12, 2) NOT NULL,

    CONSTRAINT fk_sale_items_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_sale_items_sale_company
        FOREIGN KEY (company_id, sale_id) REFERENCES sales (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_sale_items_product_company
        FOREIGN KEY (company_id, product_id) REFERENCES products (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_sale_items_quantity_positive
        CHECK (quantity > 0),
    CONSTRAINT ck_sale_items_unit_price_non_negative
        CHECK (unit_price >= 0),
    CONSTRAINT ck_sale_items_subtotal_non_negative
        CHECK (subtotal >= 0),
    CONSTRAINT ck_sale_items_subtotal_math
        CHECK (subtotal = quantity * unit_price)
);

CREATE INDEX idx_sale_items_company_sale
    ON sale_items (company_id, sale_id);

CREATE INDEX idx_sale_items_company_product
    ON sale_items (company_id, product_id);

ALTER TABLE stock_movements
    ADD CONSTRAINT fk_stock_movements_sale_company
        FOREIGN KEY (company_id, sale_id) REFERENCES sales (company_id, id) ON DELETE RESTRICT;
