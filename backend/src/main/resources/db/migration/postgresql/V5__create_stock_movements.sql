CREATE TABLE stock_movements (
    id                UUID         PRIMARY KEY,
    company_id        UUID         NOT NULL,
    product_id        UUID         NOT NULL,
    sale_id           UUID,
    movement_type     VARCHAR(30)  NOT NULL,
    quantity_change   INTEGER      NOT NULL,
    previous_quantity INTEGER      NOT NULL,
    new_quantity      INTEGER      NOT NULL,
    reason            VARCHAR(255),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_stock_movements_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_stock_movements_product_company
        FOREIGN KEY (company_id, product_id) REFERENCES products (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_stock_movements_type
        CHECK (movement_type IN ('SALE', 'PURCHASE', 'ADJUSTMENT', 'RETURN', 'CANCELLATION')),
    CONSTRAINT ck_stock_movements_quantity_change_non_zero
        CHECK (quantity_change <> 0),
    CONSTRAINT ck_stock_movements_previous_quantity_non_negative
        CHECK (previous_quantity >= 0),
    CONSTRAINT ck_stock_movements_new_quantity_non_negative
        CHECK (new_quantity >= 0),
    CONSTRAINT ck_stock_movements_quantity_math
        CHECK (previous_quantity + quantity_change = new_quantity)
);

CREATE INDEX idx_stock_movements_company_id
    ON stock_movements (company_id);

CREATE INDEX idx_stock_movements_company_product_created
    ON stock_movements (company_id, product_id, created_at DESC);

CREATE INDEX idx_stock_movements_company_created
    ON stock_movements (company_id, created_at DESC);

CREATE INDEX idx_stock_movements_sale_id
    ON stock_movements (company_id, sale_id)
    WHERE sale_id IS NOT NULL;
