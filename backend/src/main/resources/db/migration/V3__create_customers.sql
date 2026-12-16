CREATE TABLE customers (
    id           UUID         PRIMARY KEY,
    company_id   UUID         NOT NULL,
    cpf          VARCHAR(11)  NOT NULL,
    name         VARCHAR(150) NOT NULL,
    photo        VARCHAR(500),
    whatsapp     VARCHAR(20),
    postal_code  VARCHAR(8),
    street       VARCHAR(150),
    number       VARCHAR(20),
    complement   VARCHAR(100),
    neighborhood VARCHAR(100),
    city         VARCHAR(100),
    state        VARCHAR(2),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted_at   TIMESTAMPTZ,

    CONSTRAINT fk_customers_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT uq_customers_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT ck_customers_cpf_length
        CHECK (char_length(cpf) = 11),
    CONSTRAINT ck_customers_postal_code_length
        CHECK (postal_code IS NULL OR char_length(postal_code) = 8),
    CONSTRAINT ck_customers_state_length
        CHECK (state IS NULL OR char_length(state) = 2)
);

CREATE UNIQUE INDEX uq_customers_company_cpf_active
    ON customers (company_id, cpf)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_customers_company_id
    ON customers (company_id);

CREATE INDEX idx_customers_company_name
    ON customers (company_id, name)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_customers_company_cpf
    ON customers (company_id, cpf);
