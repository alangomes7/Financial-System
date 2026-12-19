PRAGMA foreign_keys = OFF;

CREATE TABLE customers_new (
    id                 VARCHAR(36)  PRIMARY KEY,
    company_id         VARCHAR(36)  NOT NULL,
    cpf                VARCHAR(14)  NOT NULL,
    customer_type      VARCHAR(20)  NOT NULL DEFAULT 'INDIVIDUAL',
    document_number    VARCHAR(14)  NOT NULL,
    name               VARCHAR(150) NOT NULL,
    photo              VARCHAR(500),
    photo_storage_key  VARCHAR(500),
    photo_content_type VARCHAR(100),
    whatsapp           VARCHAR(20),
    postal_code        VARCHAR(8),
    street             VARCHAR(150),
    number             VARCHAR(20),
    complement         VARCHAR(100),
    neighborhood       VARCHAR(100),
    city               VARCHAR(100),
    state              VARCHAR(2),
    created_at         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at         TIMESTAMP,

    CONSTRAINT fk_customers_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT uq_customers_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT ck_customers_postal_code_length
        CHECK (postal_code IS NULL OR length(postal_code) = 8),
    CONSTRAINT ck_customers_state_length
        CHECK (state IS NULL OR length(state) = 2),
    CONSTRAINT ck_customers_customer_type
        CHECK (customer_type IN ('INDIVIDUAL', 'COMPANY'))
);

INSERT INTO customers_new (
    id,
    company_id,
    cpf,
    customer_type,
    document_number,
    name,
    photo,
    photo_storage_key,
    photo_content_type,
    whatsapp,
    postal_code,
    street,
    number,
    complement,
    neighborhood,
    city,
    state,
    created_at,
    updated_at,
    deleted_at
)
SELECT
    id,
    company_id,
    cpf,
    'INDIVIDUAL',
    cpf,
    name,
    photo,
    photo_storage_key,
    photo_content_type,
    whatsapp,
    postal_code,
    street,
    number,
    complement,
    neighborhood,
    city,
    state,
    created_at,
    updated_at,
    deleted_at
FROM customers;

DROP TABLE customers;
ALTER TABLE customers_new RENAME TO customers;

CREATE UNIQUE INDEX uq_customers_company_cpf_active
    ON customers (company_id, cpf)
    WHERE deleted_at IS NULL;

CREATE UNIQUE INDEX uq_customers_company_document_number
    ON customers (company_id, document_number);

CREATE INDEX idx_customers_company_id
    ON customers (company_id);

CREATE INDEX idx_customers_company_name
    ON customers (company_id, name)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_customers_company_cpf
    ON customers (company_id, cpf);

CREATE INDEX idx_customers_photo_storage_key
    ON customers (photo_storage_key)
    WHERE photo_storage_key IS NOT NULL;

PRAGMA foreign_keys = ON;
