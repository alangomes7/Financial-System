CREATE TABLE companies (
    id UUID PRIMARY KEY,
    singleton_key BOOLEAN NOT NULL DEFAULT TRUE UNIQUE,
    legal_name VARCHAR(255) NOT NULL,
    display_name VARCHAR(150) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    timezone VARCHAR(64) NOT NULL,
    contact_email VARCHAR(255),
    contact_phone VARCHAR(50),
    contact_address VARCHAR(500),
    CONSTRAINT chk_companies_singleton CHECK (singleton_key IS TRUE),
    CONSTRAINT chk_companies_currency CHECK (currency ~ '^[A-Z]{3}$')
);
