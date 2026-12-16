CREATE TABLE installments (
    id                 UUID           PRIMARY KEY,
    company_id         UUID           NOT NULL,
    sale_id            UUID           NOT NULL,
    installment_number INTEGER        NOT NULL,
    amount             NUMERIC(12, 2) NOT NULL,
    due_date           DATE           NOT NULL,
    created_at         TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_installments_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_installments_sale_company
        FOREIGN KEY (company_id, sale_id) REFERENCES sales (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_installments_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT uq_installments_sale_number
        UNIQUE (sale_id, installment_number),
    CONSTRAINT ck_installments_number_positive
        CHECK (installment_number > 0),
    CONSTRAINT ck_installments_amount_non_negative
        CHECK (amount >= 0)
);

CREATE INDEX idx_installments_company_sale_number
    ON installments (company_id, sale_id, installment_number);

CREATE INDEX idx_installments_company_due_date
    ON installments (company_id, due_date);
