CREATE TABLE company_accounts (
    id            UUID         PRIMARY KEY,
    company_id    UUID         NOT NULL,
    email         VARCHAR(150) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    last_login_at TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_company_accounts_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT uq_company_accounts_company_id UNIQUE (company_id),
    CONSTRAINT uq_company_accounts_email UNIQUE (email),
    CONSTRAINT uq_company_accounts_company_and_id UNIQUE (company_id, id)
);

CREATE UNIQUE INDEX uq_company_accounts_email_lower
    ON company_accounts (LOWER(email));

CREATE INDEX idx_company_accounts_company_id
    ON company_accounts (company_id);
