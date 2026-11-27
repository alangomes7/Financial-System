CREATE TABLE products (
    id UUID PRIMARY KEY,
    kind VARCHAR(20) NOT NULL CHECK (kind IN ('PRODUCT', 'SERVICE')),
    code VARCHAR(100),
    description VARCHAR(2000) NOT NULL,
    ncm VARCHAR(20),
    cst_csosn VARCHAR(10),
    cfop VARCHAR(10),
    unit VARCHAR(20),
    quantity_on_hand NUMERIC(19, 4),
    unit_price NUMERIC(19, 4),
    total_price NUMERIC(19, 4),
    discount NUMERIC(19, 4),
    icms_base NUMERIC(19, 4),
    icms_value NUMERIC(19, 4),
    ipi_value NUMERIC(19, 4),
    issqn_base NUMERIC(19, 4),
    issqn_value NUMERIC(19, 4),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP,
    CONSTRAINT chk_products_quantity_nonnegative
        CHECK (quantity_on_hand IS NULL OR quantity_on_hand >= 0),
    CONSTRAINT chk_products_kind_fields CHECK (
        (kind = 'PRODUCT' AND quantity_on_hand IS NOT NULL AND issqn_base IS NULL AND issqn_value IS NULL)
        OR
        (kind = 'SERVICE' AND quantity_on_hand IS NULL AND ncm IS NULL AND cst_csosn IS NULL
            AND cfop IS NULL AND icms_base IS NULL AND icms_value IS NULL AND ipi_value IS NULL)
    )
);

CREATE INDEX idx_products_code ON products(code);
CREATE INDEX idx_products_description ON products(description);
CREATE INDEX idx_products_kind_active ON products(kind, is_active);

CREATE TABLE inventory_movements (
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES products(id),
    quantity_delta NUMERIC(19, 4) NOT NULL CHECK (quantity_delta <> 0),
    reason VARCHAR(500) NOT NULL,
    actor_id UUID NOT NULL REFERENCES users(id),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_inventory_movements_product_time
    ON inventory_movements(product_id, occurred_at DESC);
