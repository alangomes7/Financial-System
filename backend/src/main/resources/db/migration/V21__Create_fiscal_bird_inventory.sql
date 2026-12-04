CREATE TABLE fiscal_issuer_settings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    singleton_key BOOLEAN NOT NULL DEFAULT TRUE UNIQUE CHECK (singleton_key),
    cnpj VARCHAR(14) NOT NULL,
    state_registration VARCHAR(20) NOT NULL,
    tax_regime VARCHAR(30) NOT NULL,
    municipality_ibge_code VARCHAR(7) NOT NULL,
    uf CHAR(2) NOT NULL CHECK (uf = 'RJ'),
    series INTEGER NOT NULL DEFAULT 1 CHECK (series BETWEEN 0 AND 999),
    environment VARCHAR(20) NOT NULL DEFAULT 'HOMOLOGATION' CHECK (environment IN ('HOMOLOGATION', 'PRODUCTION')),
    certificate_path VARCHAR(500),
    breeder_authorization VARCHAR(100),
    environmental_registration VARCHAR(100),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE birds (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    common_name VARCHAR(150) NOT NULL,
    scientific_name VARCHAR(200) NOT NULL,
    species VARCHAR(150) NOT NULL,
    band_number VARCHAR(80) NOT NULL UNIQUE,
    band_type VARCHAR(40) NOT NULL,
    sex VARCHAR(20) NOT NULL CHECK (sex IN ('MALE', 'FEMALE', 'UNKNOWN')),
    birth_date DATE,
    environmental_registration VARCHAR(100),
    breeder_registration VARCHAR(100),
    status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE' CHECK (status IN ('AVAILABLE', 'RESERVED', 'SOLD', 'TRANSFERRED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_birds_status ON birds(status);
