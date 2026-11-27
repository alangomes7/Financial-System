CREATE TABLE invoice_line_items (
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES products(id),
    kind VARCHAR(20) NOT NULL CHECK (kind IN ('PRODUCT', 'SERVICE')),
    code VARCHAR(100),
    description VARCHAR(2000) NOT NULL,
    ncm VARCHAR(20),
    cst_csosn VARCHAR(10),
    cfop VARCHAR(10),
    unit VARCHAR(20),
    quantity NUMERIC(19, 4),
    unit_price NUMERIC(19, 4),
    total_price NUMERIC(19, 4),
    discount NUMERIC(19, 4),
    icms_base NUMERIC(19, 4),
    icms_value NUMERIC(19, 4),
    ipi_value NUMERIC(19, 4),
    issqn_base NUMERIC(19, 4),
    issqn_value NUMERIC(19, 4),
    actor_id UUID NOT NULL REFERENCES users(id),
    imported_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_invoice_line_items_quantity_nonnegative
        CHECK (quantity IS NULL OR quantity >= 0),
    CONSTRAINT chk_invoice_line_items_kind_fields CHECK (
        (kind = 'PRODUCT' AND issqn_base IS NULL AND issqn_value IS NULL)
        OR
        (kind = 'SERVICE' AND ncm IS NULL AND cst_csosn IS NULL
            AND cfop IS NULL AND icms_base IS NULL AND icms_value IS NULL AND ipi_value IS NULL)
    )
);

CREATE INDEX idx_invoice_line_items_product_time
    ON invoice_line_items(product_id, imported_at DESC);
