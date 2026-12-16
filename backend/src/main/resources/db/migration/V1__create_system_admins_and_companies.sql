CREATE TABLE system_admins (
    id            UUID         PRIMARY KEY,
    name          VARCHAR(150) NOT NULL,
    email         VARCHAR(150) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    last_login_at TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_system_admins_email UNIQUE (email)
);

CREATE UNIQUE INDEX uq_system_admins_email_lower
    ON system_admins (LOWER(email));

CREATE TABLE companies (
    id             UUID         PRIMARY KEY,
    tax_identifier VARCHAR(14)  NOT NULL,
    name           VARCHAR(150) NOT NULL,
    email          VARCHAR(150) NOT NULL,
    phone          VARCHAR(20),
    postal_code    VARCHAR(8),
    street         VARCHAR(150),
    number         VARCHAR(20),
    complement     VARCHAR(100),
    neighborhood   VARCHAR(100),
    city           VARCHAR(100),
    state          VARCHAR(2),
    status         VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_companies_tax_identifier UNIQUE (tax_identifier),
    CONSTRAINT ck_companies_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT ck_companies_tax_identifier_length CHECK (char_length(tax_identifier) IN (11, 14)),
    CONSTRAINT ck_companies_state_length CHECK (state IS NULL OR char_length(state) = 2)
);

CREATE INDEX idx_companies_status ON companies (status);
CREATE INDEX idx_companies_name ON companies (name);
