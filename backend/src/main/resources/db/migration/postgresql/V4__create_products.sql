CREATE TABLE products (
    id         UUID           PRIMARY KEY,
    company_id UUID           NOT NULL,
    name       VARCHAR(150)   NOT NULL,
    quantity   INTEGER        NOT NULL DEFAULT 0,
    price      NUMERIC(12, 2) NOT NULL,
    created_at TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ,

    CONSTRAINT fk_products_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT uq_products_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT ck_products_quantity_non_negative
        CHECK (quantity >= 0),
    CONSTRAINT ck_products_price_non_negative
        CHECK (price >= 0)
);

CREATE INDEX idx_products_company_id
    ON products (company_id);

CREATE INDEX idx_products_company_name
    ON products (company_id, name)
    WHERE deleted_at IS NULL;
